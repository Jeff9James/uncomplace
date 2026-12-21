package app.uncomplace.capsule

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.net.Uri
import android.provider.Settings

/**
 * What a gesture actually does. Every action here is one a third-party app can run without an
 * accessibility service; the three that need one are listed in [CapsuleAction] and refused rather
 * than faked.
 */
class CapsuleActions(private val context: Context) {

    private val cameraManager = context.getSystemService(CameraManager::class.java)
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val targets = CapsuleTargets(context)

    private var torchOn = false
    private var torchId: String? = null

    /** The session the transport actions drive. Set by the media watcher. */
    var media: MediaController? = null

    fun run(action: CapsuleAction): Boolean = when (action) {
        CapsuleAction.Nothing, CapsuleAction.Expand -> false
        CapsuleAction.PlayPause -> transport { controller ->
            if (controller.playbackState?.state == PlaybackState.STATE_PLAYING) {
                controller.transportControls.pause()
            } else {
                controller.transportControls.play()
            }
        }
        CapsuleAction.Next -> transport { it.transportControls.skipToNext() }
        CapsuleAction.Previous -> transport { it.transportControls.skipToPrevious() }
        CapsuleAction.Flashlight -> toggleTorch()
        CapsuleAction.VolumeUp -> adjustVolume(AudioManager.ADJUST_RAISE)
        CapsuleAction.VolumeDown -> adjustVolume(AudioManager.ADJUST_LOWER)
        CapsuleAction.BrightnessUp -> adjustBrightness(0.1f)
        CapsuleAction.BrightnessDown -> adjustBrightness(-0.1f)
        CapsuleAction.LockScreen -> CapsuleSystem.lock(context)
        CapsuleAction.Back -> CapsuleSystem.back(context)
        CapsuleAction.Home -> CapsuleSystem.home(context)
        CapsuleAction.Recents -> CapsuleSystem.recents(context)
        CapsuleAction.RotateToggle -> CapsuleSystem.toggleRotation(context)
        CapsuleAction.DndToggle -> CapsuleSystem.toggleDnd(context)
        CapsuleAction.OpenApp -> targets.openApp(context)
        CapsuleAction.Call -> targets.callContact(context)
        CapsuleAction.OpenWebsite -> targets.openWebsite(context)
        // The overlay's own business, not an action a service can run from here: the menu and
        // the mirror are cards of the capsule's, and these two are handled in the overlay.
        CapsuleAction.OpenMenu,
        CapsuleAction.OpenNotifications,
        CapsuleAction.Screenshot,
        CapsuleAction.Mirror,
        -> false
    }

    /**
     * Opens an app from the notch menu. A launch from a service is allowed here because the
     * capsule holds draw-over-other-apps, which is one of Android's exemptions from the
     * background activity start limit.
     */
    fun launch(component: String): Boolean {
        val name = ComponentName.unflattenFromString(component) ?: return false
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            this.component = name
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        }
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    private fun transport(block: (MediaController) -> Unit): Boolean {
        val controller = media ?: return false
        return runCatching { block(controller) }.isSuccess
    }

    private fun adjustVolume(direction: Int): Boolean = runCatching {
        audioManager?.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            direction,
            AudioManager.FLAG_SHOW_UI,
        )
    }.isSuccess

    /**
     * System brightness needs WRITE_SETTINGS. Without it the action sends the person to the grant
     * instead of doing nothing, because a silent no-op is the thing that makes a gesture feel
     * broken.
     */
    private fun adjustBrightness(delta: Float): Boolean {
        if (!Settings.System.canWrite(context)) {
            val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return runCatching { context.startActivity(intent) }.isSuccess
        }
        return runCatching {
            val current = Settings.System.getInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS,
            )
            val max = 255f
            val next = (current + delta * max).coerceIn(1f, max).toInt()
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, next)
        }.isSuccess
    }

    private fun toggleTorch(): Boolean = runCatching {
        val manager = cameraManager ?: return false
        val id = torchId ?: manager.cameraIdList.firstOrNull { candidate ->
            manager.getCameraCharacteristics(candidate)
                .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return false
        torchId = id
        torchOn = !torchOn
        manager.setTorchMode(id, torchOn)
        true
    }.getOrDefault(false)

    companion object {
        /** Whether the app holds the camera permission a torch needs on this device. */
        fun canUseTorch(context: Context): Boolean =
            context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    }
}
