package app.uncomplace.onehanded

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.annotation.StringRes
import app.uncomplace.R
import app.uncomplace.data.OneHandedAction
import app.uncomplace.data.OneHandedSlider
import app.uncomplace.flow.FlowAction
import app.uncomplace.flow.FlowRule
import app.uncomplace.flow.FlowRun
import app.uncomplace.flow.FlowRuntime

/** What running a slice did, so the ring can say why something did not happen. */
sealed interface OneHandedResult {
    data object Done : OneHandedResult

    /** The action is real, but Android will not let a launcher do it without the user's say-so. */
    data class NeedsPermission(
        val intent: Intent?,
        @StringRes val message: Int,
    ) : OneHandedResult

    /** The phone cannot do it at all: no flash on this camera, no way in on this version. */
    data class Unavailable(@StringRes val message: Int) : OneHandedResult
}

/**
 * The actions and sliders, done through the public Android APIs a home screen is allowed to use.
 *
 * Pie has over seventy actions because it runs in an accessibility service, which can press back,
 * open the notification shade, lock the phone and read the screen. A launcher has no such service
 * and Play's policy treats one added for a pie menu as a decision, not an implementation detail,
 * so this catalog is only what a launcher can honestly do. docs/ONE-HANDED.md carries the full list of
 * what that leaves out and why.
 */
object OneHandedRuntime {

    /** The camera with a flash, found once. Null when this phone has none. */
    private var torchCamera: String? = null

    /** What this app last set the torch to. Android offers no way to read it back. */
    private var torchOn = false

    /**
     * Whether a toggle is on, for the dot on its slice. Null means "not knowable from here",
     * which is drawn as no dot rather than as off.
     */
    fun isOn(context: Context, action: OneHandedAction): Boolean? = when (action) {
        OneHandedAction.AUTO_ROTATE -> Settings.System.getInt(
            context.contentResolver,
            Settings.System.ACCELEROMETER_ROTATION,
            0,
        ) == 1

        OneHandedAction.DO_NOT_DISTURB -> {
            val manager = context.getSystemService(NotificationManager::class.java)
            if (manager == null || !manager.isNotificationPolicyAccessGranted) {
                null
            } else {
                manager.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
            }
        }

        // The torch has no readable state: the camera service does not hand it back.
        OneHandedAction.FLASHLIGHT -> if (torchCamera == null) null else torchOn
        // A global action is a press, not a state.
        OneHandedAction.WIFI,
        OneHandedAction.SETTINGS,
        OneHandedAction.BACK,
        OneHandedAction.HOME,
        OneHandedAction.RECENTS,
        OneHandedAction.NOTIFICATIONS,
        OneHandedAction.QUICK_SETTINGS,
        OneHandedAction.POWER_MENU,
        OneHandedAction.LOCK_SCREEN,
        OneHandedAction.SCREENSHOT,
        -> null
    }

    fun run(context: Context, action: OneHandedAction): OneHandedResult {
        val global = action.global
        if (global != null) return runGlobal(context, global)
        return when (action) {
            OneHandedAction.FLASHLIGHT -> toggleTorch(context)
            OneHandedAction.AUTO_ROTATE -> toggleAutoRotate(context)
            OneHandedAction.DO_NOT_DISTURB -> toggleDoNotDisturb(context)
            OneHandedAction.WIFI -> openWifi(context)
            OneHandedAction.SETTINGS -> openSettings(context)
            else -> OneHandedResult.Unavailable(R.string.pie_action_missing)
        }
    }

    /**
     * Back, home, recents, the shade, quick settings, the power menu, lock and screenshot.
     *
     * None of them is a launcher API: they are global actions, which only an accessibility
     * service can perform. Serial 13's FlowAccessibilityService is that service, so the slice
     * goes through the flow runner rather than through a second service of the pie's own. With
     * accessibility off the slice says so and opens the page that turns it on; nothing else in
     * the ring depends on it.
     */
    fun runGlobal(context: Context, name: String): OneHandedResult {
        if (!FlowRuntime.hasAccessibility()) {
            return OneHandedResult.NeedsPermission(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                R.string.pie_needs_accessibility,
            )
        }
        val rule = FlowRule(id = ONE_HANDED_RULE_ID, name = ONE_HANDED_RULE_NAME)
        val step = FlowAction(FlowAction.TYPE_GLOBAL, target = name)
        val results = runCatching {
            FlowRuntime.runner(context).execute(FlowRun(rule, listOf(step)))
        }.getOrElse {
            return OneHandedResult.Unavailable(R.string.pie_action_missing)
        }
        return if (results.all { it.ok }) {
            OneHandedResult.Done
        } else {
            OneHandedResult.Unavailable(R.string.pie_action_missing)
        }
    }

    fun runHold(context: Context, actionId: String): OneHandedResult? =
        OneHandedAction.of(actionId)?.let { run(context, it) }

    private fun toggleTorch(context: Context): OneHandedResult {
        val manager = context.getSystemService(CameraManager::class.java)
            ?: return OneHandedResult.Unavailable(R.string.pie_flashlight_missing)
        val camera = torchCamera ?: findTorchCamera(manager)
            ?: return OneHandedResult.Unavailable(R.string.pie_flashlight_missing)
        torchCamera = camera
        return runCatching {
            manager.setTorchMode(camera, !torchOn)
            torchOn = !torchOn
            OneHandedResult.Done
        }.getOrElse { OneHandedResult.Unavailable(R.string.pie_flashlight_missing) }
    }

    private fun findTorchCamera(manager: CameraManager): String? = runCatching {
        manager.cameraIdList.firstOrNull { id ->
            manager.getCameraCharacteristics(id)
                .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
    }.getOrNull()

    private fun toggleAutoRotate(context: Context): OneHandedResult {
        if (!Settings.System.canWrite(context)) {
            return OneHandedResult.NeedsPermission(
                writeSettingsIntent(context),
                R.string.pie_needs_write_settings,
            )
        }
        val current = Settings.System.getInt(
            context.contentResolver,
            Settings.System.ACCELEROMETER_ROTATION,
            0,
        )
        val next = if (current == 1) 0 else 1
        return runCatching {
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.ACCELEROMETER_ROTATION,
                next,
            )
            OneHandedResult.Done
        }.getOrElse {
            OneHandedResult.NeedsPermission(writeSettingsIntent(context), R.string.pie_needs_write_settings)
        }
    }

    private fun toggleDoNotDisturb(context: Context): OneHandedResult {
        val manager = context.getSystemService(NotificationManager::class.java)
            ?: return OneHandedResult.Unavailable(R.string.pie_dnd_missing)
        if (!manager.isNotificationPolicyAccessGranted) {
            return OneHandedResult.NeedsPermission(
                Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                R.string.pie_needs_policy_access,
            )
        }
        val on = manager.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
        return runCatching {
            manager.setInterruptionFilter(
                if (on) {
                    NotificationManager.INTERRUPTION_FILTER_ALL
                } else {
                    NotificationManager.INTERRUPTION_FILTER_PRIORITY
                },
            )
            OneHandedResult.Done
        }.getOrElse { OneHandedResult.Unavailable(R.string.pie_dnd_missing) }
    }

    private fun openWifi(context: Context): OneHandedResult = runCatching {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Intent(Settings.Panel.ACTION_WIFI)
        } else {
            Intent(Settings.ACTION_WIFI_SETTINGS)
        }
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        OneHandedResult.Done
    }.getOrElse { OneHandedResult.Unavailable(R.string.pie_wifi_missing) }

    private fun openSettings(context: Context): OneHandedResult = runCatching {
        context.startActivity(
            Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        OneHandedResult.Done
    }.getOrElse { OneHandedResult.Unavailable(R.string.pie_wifi_missing) }

    private fun writeSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS)
            .setData(Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    // --- sliders -----------------------------------------------------------------------------

    /** The slider's position, 0 to 1, read from the phone rather than remembered. */
    fun sliderValue(context: Context, slider: OneHandedSlider): Float = runCatching {
        when (slider) {
            OneHandedSlider.MEDIA_VOLUME -> volumeFraction(context, AudioManager.STREAM_MUSIC)
            OneHandedSlider.RING_VOLUME -> volumeFraction(context, AudioManager.STREAM_RING)
            OneHandedSlider.ALARM_VOLUME -> volumeFraction(context, AudioManager.STREAM_ALARM)
            OneHandedSlider.BRIGHTNESS -> brightnessFraction(context)
        }
    }.getOrDefault(0f)

    fun setSlider(context: Context, slider: OneHandedSlider, value: Float): OneHandedResult = runCatching {
        when (slider) {
            OneHandedSlider.MEDIA_VOLUME -> setVolume(context, AudioManager.STREAM_MUSIC, value)
            OneHandedSlider.RING_VOLUME -> setVolume(context, AudioManager.STREAM_RING, value)
            OneHandedSlider.ALARM_VOLUME -> setVolume(context, AudioManager.STREAM_ALARM, value)
            OneHandedSlider.BRIGHTNESS -> setBrightness(context, value)
        }
    }.getOrElse {
        OneHandedResult.NeedsPermission(writeSettingsIntent(context), R.string.pie_needs_write_settings)
    }

    private fun volumeFraction(context: Context, stream: Int): Float {
        val audio = context.getSystemService(AudioManager::class.java) ?: return 0f
        val max = audio.getStreamMaxVolume(stream)
        if (max <= 0) return 0f
        return audio.getStreamVolume(stream).toFloat() / max
    }

    private fun setVolume(context: Context, stream: Int, value: Float): OneHandedResult {
        val audio = context.getSystemService(AudioManager::class.java)
            ?: return OneHandedResult.Unavailable(R.string.pie_volume_missing)
        val max = audio.getStreamMaxVolume(stream)
        val target = Math.round(value.coerceIn(0f, 1f) * max)
        audio.setStreamVolume(stream, target, 0)
        return OneHandedResult.Done
    }

    private fun brightnessFraction(context: Context): Float {
        val level = Settings.System.getInt(
            context.contentResolver,
            Settings.System.SCREEN_BRIGHTNESS,
            128,
        )
        return (level.coerceIn(0, MAX_BRIGHTNESS).toFloat() / MAX_BRIGHTNESS)
    }

    private fun setBrightness(context: Context, value: Float): OneHandedResult {
        if (!Settings.System.canWrite(context)) {
            return OneHandedResult.NeedsPermission(
                writeSettingsIntent(context),
                R.string.pie_needs_write_settings,
            )
        }
        val level = Math.round(value.coerceIn(0f, 1f) * MAX_BRIGHTNESS).coerceAtLeast(1)
        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, level)
        return OneHandedResult.Done
    }

    /** The 0-255 range `Settings.System.SCREEN_BRIGHTNESS` uses on every phone that has it. */
    private const val MAX_BRIGHTNESS = 255

    /** A rule that exists only for the length of one slice press; the runner wants one. */
    private const val ONE_HANDED_RULE_ID = "pie"
    private const val ONE_HANDED_RULE_NAME = "One Handed Mode"
}
