package app.uncomplace.flow

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.WindowManager

/** What one step did. The drawer shows the failures instead of pretending everything ran. */
data class FlowStepResult(val action: FlowAction, val ok: Boolean, val note: String = "")

/**
 * Runs the actions the engine planned.
 *
 * Everything that needs a system privilege says so in the result rather than failing silently:
 * a global action with no accessibility service, a rotation with no write-settings grant, a shell
 * command with no Shizuku. The rule still runs as far as it can, and the person is told which
 * step stopped it.
 */
class FlowRunner(
    private val context: Context,
    private val rules: () -> List<FlowRule>,
    private val accessibility: () -> AccessibilityService?,
    private val clipboard: ClipboardHistory? = null,
) {

    /**
     * One action on its own, for a caller that has already decided what to run: the capsule's
     * gestures come through here, so a system action has one implementation in the app rather
     * than one for rules and another for the notch.
     */
    fun perform(action: FlowAction): FlowStepResult = runOne(action, mutableMapOf(), 0)

    /** Executes [run] in order. Chained rules run too, but never in a loop. */
    fun execute(run: FlowRun, depth: Int = 0, vars: MutableMap<String, String> = mutableMapOf()): List<FlowStepResult> {
        val results = ArrayList<FlowStepResult>(run.actions.size)
        val scope = vars.apply { putAll(run.rule.vars) }
        for (action in run.actions) {
            val result = runOne(action, scope, depth)
            results += result
            if (!result.ok && !action.continueOnFailure) break
        }
        return results
    }

    private fun runOne(
        action: FlowAction,
        vars: MutableMap<String, String>,
        depth: Int,
    ): FlowStepResult = when (action.type) {
        FlowAction.TYPE_LAUNCH -> launchPackage(action.target)
        FlowAction.TYPE_URL -> openUrl(action.target)
        FlowAction.TYPE_GLOBAL -> globalAction(action.target)
        FlowAction.TYPE_SCROLL -> scroll(action.target)
        FlowAction.TYPE_ROTATE -> rotate(action.target)
        FlowAction.TYPE_APP_INFO -> start(action, Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        FlowAction.TYPE_UNINSTALL -> start(action, Intent.ACTION_DELETE)
        FlowAction.TYPE_COPY -> copy(action.value)
        FlowAction.TYPE_SHELL -> shell(action.target)
        FlowAction.TYPE_WAIT -> {
            runCatching { Thread.sleep(action.ms.toLong()) }
            FlowStepResult(action, true)
        }
        FlowAction.TYPE_SET -> {
            vars[action.target] = action.value
            FlowStepResult(action, true)
        }
        FlowAction.TYPE_FLOW -> runRule(action, vars, depth)
        else -> FlowStepResult(action, false, "Unknown action \"${action.type}\"")
    }

    private fun launchPackage(packageName: String): FlowStepResult {
        val action = FlowAction(FlowAction.TYPE_LAUNCH, target = packageName)
        if (packageName.isBlank()) return FlowStepResult(action, false, "No app chosen")
        val intent = context.packageManager.getLaunchIntentForPackage(packageName)
            ?: return FlowStepResult(action, false, "Not installed")
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return runCatching {
            context.startActivity(intent)
            FlowStepResult(action, true)
        }.getOrElse { FlowStepResult(action, false, it.javaClass.simpleName) }
    }

    private fun openUrl(url: String): FlowStepResult {
        val action = FlowAction(FlowAction.TYPE_URL, target = url)
        if (url.isBlank()) return FlowStepResult(action, false, "No link")
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            FlowStepResult(action, true)
        }.getOrElse { FlowStepResult(action, false, "No app opens links") }
    }

    private fun globalAction(name: String): FlowStepResult {
        val action = FlowAction(FlowAction.TYPE_GLOBAL, target = name)
        val service = accessibility()
            ?: return FlowStepResult(action, false, "Accessibility service is off")
        val code = when (name) {
            "back" -> AccessibilityService.GLOBAL_ACTION_BACK
            "home" -> AccessibilityService.GLOBAL_ACTION_HOME
            "recents" -> AccessibilityService.GLOBAL_ACTION_RECENTS
            "notifications" -> AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS
            "quickSettings" -> AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS
            "powerDialog" -> AccessibilityService.GLOBAL_ACTION_POWER_DIALOG
            "lockScreen" -> AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN
            "screenshot" ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT
                } else {
                    return FlowStepResult(action, false, "Screenshot needs Android 9")
                }
            // Puts the task in front into split screen, which is the same thing the long press on
            // Recents does. Android 8 is this app's floor, so no version check is needed.
            "splitScreen" -> AccessibilityService.GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN
            else -> return FlowStepResult(action, false, "Unknown system action \"$name\"")
        }
        val ok = runCatching { service.performGlobalAction(code) }.getOrDefault(false)
        return FlowStepResult(action, ok, if (ok) "" else "The system refused it")
    }

    /**
     * A swipe up or down the middle of the screen, through the accessibility gesture API.
     *
     * This is the app's only swipe. Scroll down and up are one flick, page down and up are a
     * longer one, and the two "to the end" actions are a run of flicks dispatched as a single
     * gesture: [ScrollPlan] holds the distances and the timing, and this method only turns them
     * into a gesture, so the ring, a rule and the capsule all swipe the same way.
     */
    private fun scroll(direction: String): FlowStepResult {
        val action = FlowAction(FlowAction.TYPE_SCROLL, target = direction)
        val service = accessibility()
            ?: return FlowStepResult(action, false, "Accessibility service is off")
        val strokes = ScrollPlan.of(direction)
            ?: return FlowStepResult(action, false, "Unknown scroll \"$direction\"")
        val metrics = displayMetrics()
        val x = metrics.widthPixels / 2f
        val height = metrics.heightPixels.toFloat()
        val builder = GestureDescription.Builder()
        for (stroke in strokes) {
            val path = Path().apply {
                moveTo(x, height * stroke.from)
                lineTo(x, height * stroke.to)
            }
            builder.addStroke(
                GestureDescription.StrokeDescription(path, stroke.startMs, stroke.durationMs),
            )
        }
        val gesture = runCatching { builder.build() }.getOrElse {
            return FlowStepResult(action, false, "The screen is too small for that swipe")
        }
        val ok = runCatching { service.dispatchGesture(gesture, null, null) }.getOrDefault(false)
        return FlowStepResult(action, ok, if (ok) "" else "The system refused the gesture")
    }

    private fun rotate(mode: String): FlowStepResult {
        val action = FlowAction(FlowAction.TYPE_ROTATE, target = mode)
        if (!Settings.System.canWrite(context)) {
            return FlowStepResult(action, false, "Modify system settings is not granted")
        }
        val value = when (mode) {
            "portrait" -> 0
            "landscape" -> 1
            else -> -1
        }
        val ok = runCatching {
            if (value < 0) {
                Settings.System.putInt(
                    context.contentResolver,
                    Settings.System.ACCELEROMETER_ROTATION,
                    1,
                )
            } else {
                Settings.System.putInt(
                    context.contentResolver,
                    Settings.System.ACCELEROMETER_ROTATION,
                    0,
                )
                Settings.System.putInt(
                    context.contentResolver,
                    Settings.System.USER_ROTATION,
                    value,
                )
            }
            true
        }.getOrDefault(false)
        return FlowStepResult(action, ok, if (ok) "" else "The system refused it")
    }

    private fun start(action: FlowAction, intentAction: String): FlowStepResult {
        if (action.target.isBlank()) return FlowStepResult(action, false, "No app chosen")
        val intent = Intent(intentAction, Uri.parse("package:${action.target}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            FlowStepResult(action, true)
        }.getOrElse { FlowStepResult(action, false, "No app answers that") }
    }

    private fun copy(text: String): FlowStepResult {
        val action = FlowAction(FlowAction.TYPE_COPY, value = text)
        val manager = context.getSystemService(ClipboardManager::class.java)
            ?: return FlowStepResult(action, false, "No clipboard on this device")
        return runCatching {
            manager.setPrimaryClip(ClipData.newPlainText("uncomplace", text))
            clipboard?.record(text)
            FlowStepResult(action, true)
        }.getOrElse { FlowStepResult(action, false, "The clipboard refused it") }
    }

    /**
     * Shell commands are the one action this build cannot run. Shizuku is a separate app with its
     * own client library; until that is wired in, the step reports what is missing instead of
     * pretending to have run anything.
     */
    private fun shell(command: String): FlowStepResult {
        val action = FlowAction(FlowAction.TYPE_SHELL, target = command)
        val note = if (isInstalled(SHIZUKU_PACKAGE)) {
            "Shizuku is installed, but this build has no Shizuku client wired in"
        } else {
            "Shizuku is not installed"
        }
        return FlowStepResult(action, false, note)
    }

    private fun runRule(action: FlowAction, vars: MutableMap<String, String>, depth: Int): FlowStepResult {
        if (depth >= MAX_CHAIN) return FlowStepResult(action, false, "Chained too deep")
        val next = rules().firstOrNull { it.id == action.target }
            ?: return FlowStepResult(action, false, "No rule \"${action.target}\"")
        val results = execute(FlowRun(next, next.actions), depth + 1, vars)
        val failure = results.firstOrNull { !it.ok }
        return if (failure == null) {
            FlowStepResult(action, true)
        } else {
            FlowStepResult(action, false, failure.note)
        }
    }

    fun isInstalled(packageName: String): Boolean = runCatching {
        context.packageManager.getPackageInfo(packageName, 0) != null
    }.getOrDefault(false)

    private fun displayMetrics(): DisplayMetrics {
        val windowManager = context.getSystemService(WindowManager::class.java)
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager?.defaultDisplay?.getRealMetrics(metrics)
        return metrics
    }

    private companion object {
        const val MAX_CHAIN = 5
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    }
}
