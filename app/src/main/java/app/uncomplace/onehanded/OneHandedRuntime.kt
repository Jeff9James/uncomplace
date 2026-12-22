package app.uncomplace.onehanded

import android.app.NotificationManager
import android.content.ComponentName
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
import app.uncomplace.data.OneHandedHold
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

    /** The strength this app last set, on the phones whose flash has levels. */
    private var torchStrength = 1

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

        OneHandedAction.ADAPTIVE_BRIGHTNESS -> Settings.System.getInt(
            context.contentResolver,
            Settings.System.SCREEN_BRIGHTNESS_MODE,
            Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL,
        ) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC

        OneHandedAction.RINGER_SILENT -> ringerMode(context) == AudioManager.RINGER_MODE_SILENT
        OneHandedAction.RINGER_VIBRATE -> ringerMode(context) == AudioManager.RINGER_MODE_VIBRATE
        OneHandedAction.RINGER_NORMAL -> ringerMode(context) == AudioManager.RINGER_MODE_NORMAL

        // Everything else is a press, a page or a step, not a state to show a dot for.
        else -> null
    }

    private fun ringerMode(context: Context): Int =
        runCatching {
            context.getSystemService(AudioManager::class.java)?.ringerMode
        }.getOrNull() ?: AudioManager.RINGER_MODE_NORMAL

    fun run(context: Context, action: OneHandedAction): OneHandedResult {
        val global = action.global
        if (global != null) return runGlobal(context, global)
        return when (action) {
            OneHandedAction.PRIVACY_VEIL -> togglePrivacyVeil(context)
            OneHandedAction.FLASHLIGHT -> toggleTorch(context)
            OneHandedAction.AUTO_ROTATE -> toggleAutoRotate(context)
            OneHandedAction.DO_NOT_DISTURB -> toggleDoNotDisturb(context)
            OneHandedAction.WIFI -> openWifi(context)
            OneHandedAction.SETTINGS -> openSettings(context)
            // The rest of the catalog: scrolling, media, toggles, app launches and settings
            // pages, each one either done with a public API or reported with the grant it needs.
            else -> OneHandedRun.run(context, action)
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
    /** The privacy veil from the ring: on if it is off, off if it is on. */
    fun togglePrivacyVeil(context: Context): OneHandedResult {
        val store = app.uncomplace.privacy.PrivacyVeilStore(context)
        val next = store.update { it.copy(enabled = !it.enabled) }
        if (next.enabled) {
            if (!android.provider.Settings.canDrawOverlays(context)) {
                return OneHandedResult.NeedsPermission(
                    android.content.Intent(
                        android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        android.net.Uri.parse("package:" + context.packageName),
                    ),
                    app.uncomplace.R.string.privacy_overlay_note,
                )
            }
            app.uncomplace.privacy.PrivacyVeilService.start(context)
        } else {
            app.uncomplace.privacy.PrivacyVeilService.stop(context)
        }
        return OneHandedResult.Done
    }

    fun runGlobal(context: Context, name: String): OneHandedResult =
        runFlow(context, FlowAction(FlowAction.TYPE_GLOBAL, target = name))

    /**
     * One step through the app's single flow runner: a global action, a scroll, a rotation.
     *
     * Serial 13's FlowAccessibilityService is the app's only accessibility service, so this is
     * the same call the drawer's rules make. [needsAccessibility] is false for the steps that
     * need a different grant and check it themselves.
     */
    internal fun runFlow(
        context: Context,
        action: FlowAction,
        needsAccessibility: Boolean = true,
    ): OneHandedResult {
        if (needsAccessibility && !FlowRuntime.hasAccessibility()) {
            return OneHandedResult.NeedsPermission(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                R.string.pie_needs_accessibility,
            )
        }
        val rule = FlowRule(id = ONE_HANDED_RULE_ID, name = ONE_HANDED_RULE_NAME)
        val results = runCatching {
            FlowRuntime.runner(context).execute(FlowRun(rule, listOf(action)))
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

    /**
     * Running a hold's target, wherever the hold was: on a slice, on a group, or on the ring's
     * centre. [OneHandedHold.Ring] returns null, because opening a ring is the ring's own move.
     */
    fun runTarget(
        context: Context,
        hold: OneHandedHold,
        appComponent: String?,
    ): OneHandedResult? = when (hold) {
        is OneHandedHold.Ring -> null
        is OneHandedHold.Action -> run(context, hold.action)
        is OneHandedHold.App -> openApp(context, hold.component)
        OneHandedHold.AppInfo -> openAppInfo(context, appComponent)
    }

    /** The app's own launcher entry, the same intent the home screen uses to open it. */
    private fun openApp(context: Context, component: String): OneHandedResult {
        val name = ComponentName.unflattenFromString(component)
            ?: return OneHandedResult.Unavailable(R.string.pie_action_missing)
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            this.component = name
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        }
        return runCatching {
            context.startActivity(intent)
            OneHandedResult.Done
        }.getOrElse { OneHandedResult.Unavailable(R.string.pie_action_missing) }
    }

    /**
     * An app's own settings page, which is what "app info" means on Android and the only route
     * that needs no permission and no service. Force stop is deliberately not here: it needs
     * either KILL_BACKGROUND_PROCESSES, which cannot stop a foreground app, or a click-by-text
     * step in the flow runner, which does not exist yet. See docs/ONE-HANDED.md.
     *
     * The one place that intent is built: a hold on an app slice passes its component, and the
     * "app info for the app in front" action passes a package it worked out for itself.
     */
    fun appInfo(context: Context, packageName: String): OneHandedResult {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:$packageName")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            OneHandedResult.Done
        }.getOrElse { OneHandedResult.Unavailable(R.string.pie_action_missing) }
    }

    private fun openAppInfo(context: Context, appComponent: String?): OneHandedResult {
        val packageName = appComponent
            ?.let { ComponentName.unflattenFromString(it)?.packageName }
            ?: return OneHandedResult.Unavailable(R.string.pie_action_missing)
        return appInfo(context, packageName)
    }

    /**
     * That app's own notification page, which Android 8 and later answer directly.
     *
     * It is the same page the system shows from App info, one tap shorter, and it needs no
     * permission: it is a settings screen, not a change.
     */
    fun appNotifications(context: Context, packageName: String): OneHandedResult {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            OneHandedResult.Done
        }.getOrElse { OneHandedResult.Unavailable(R.string.onehanded_no_page) }
    }

    private fun toggleTorch(context: Context): OneHandedResult {
        val manager = context.getSystemService(CameraManager::class.java)
            ?: return OneHandedResult.Unavailable(R.string.pie_flashlight_missing)
        val camera = torchCamera ?: findTorchCamera(manager)
            ?: return OneHandedResult.Unavailable(R.string.pie_flashlight_missing)
        torchCamera = camera
        // Turning it on uses the strength the capsule already stores, so the ring and the capsule
        // are one torch with one level rather than two switches that disagree. A flash with a
        // single level, or an Android older than 13, has nothing to set and takes the plain call.
        val capsuleLevel = runCatching {
            app.uncomplace.capsule.CapsuleControlsStore(context).torchLevel
        }.getOrNull()
        val max = torchMaxLevel(context)
        return runCatching {
            if (!torchOn && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                max > 1 && capsuleLevel != null
            ) {
                manager.turnOnTorchWithStrengthLevel(camera, capsuleLevel.coerceIn(1, max))
                torchStrength = capsuleLevel.coerceIn(1, max)
            } else {
                manager.setTorchMode(camera, !torchOn)
            }
            torchOn = !torchOn
            OneHandedResult.Done
        }.getOrElse { OneHandedResult.Unavailable(R.string.pie_flashlight_missing) }
    }

    /**
     * How strong the torch can be, and where it is now.
     *
     * Android hands back no current level, so the slider shows the level this app last set and
     * says nothing on a phone whose flash has only one level, which is most of them.
     */
    private fun torchStrengthFraction(context: Context): Float {
        val max = torchMaxLevel(context)
        if (max <= 1) return 1f
        return (torchStrength.toFloat() / max.toFloat()).coerceIn(0f, 1f)
    }

    private fun setTorchStrength(context: Context, value: Float): OneHandedResult {
        val manager = context.getSystemService(CameraManager::class.java)
            ?: return OneHandedResult.Unavailable(R.string.pie_flashlight_missing)
        val camera = torchCamera ?: findTorchCamera(manager)
            ?: return OneHandedResult.Unavailable(R.string.pie_flashlight_missing)
        torchCamera = camera
        val max = torchMaxLevel(context)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || max <= 1) {
            return OneHandedResult.Unavailable(R.string.onehanded_torch_no_levels)
        }
        val level = Math.round(value.coerceIn(0f, 1f) * max).coerceIn(1, max)
        return runCatching {
            manager.turnOnTorchWithStrengthLevel(camera, level)
            torchOn = true
            torchStrength = level
            OneHandedResult.Done
        }.getOrElse { OneHandedResult.Unavailable(R.string.pie_flashlight_missing) }
    }

    /** The strongest level this phone's flash reports. 0 when there is no flash to ask. */
    private fun torchMaxLevel(context: Context): Int = runCatching {
        val manager = context.getSystemService(CameraManager::class.java) ?: return 0
        val camera = torchCamera ?: findTorchCamera(manager) ?: return 0
        torchCamera = camera
        manager.getCameraCharacteristics(camera)
            .get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1
    }.getOrDefault(0)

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

    internal fun writeSettingsIntent(context: Context): Intent =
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
            OneHandedSlider.FLASHLIGHT_STRENGTH -> torchStrengthFraction(context)
            OneHandedSlider.SONG_POSITION -> OneHandedMedia.positionFraction(context)
        }
    }.getOrDefault(0f)

    fun setSlider(context: Context, slider: OneHandedSlider, value: Float): OneHandedResult = runCatching {
        when (slider) {
            OneHandedSlider.MEDIA_VOLUME -> setVolume(context, AudioManager.STREAM_MUSIC, value)
            OneHandedSlider.RING_VOLUME -> setVolume(context, AudioManager.STREAM_RING, value)
            OneHandedSlider.ALARM_VOLUME -> setVolume(context, AudioManager.STREAM_ALARM, value)
            OneHandedSlider.BRIGHTNESS -> setBrightness(context, value)
            OneHandedSlider.FLASHLIGHT_STRENGTH -> setTorchStrength(context, value)
            OneHandedSlider.SONG_POSITION -> OneHandedMedia.seek(context, value)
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
