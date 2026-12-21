package app.uncomplace.capsule

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * The flashlight as a control rather than a switch: whether it is on, and how strong it is on a
 * phone whose flash reports more than one strength level.
 *
 * The on/off state is never assumed. [CameraManager.registerTorchCallback] reports the current
 * state on registration and every change after it, including a change another app made, so the
 * switch in the capsule and the gesture action cannot drift apart.
 */
class CapsuleTorch(context: Context, private val store: CapsuleControlsStore) {

    private val appContext = context.applicationContext
    private val manager = appContext.getSystemService(CameraManager::class.java)
    private val handler = Handler(Looper.getMainLooper())

    /** The camera whose flash is the torch, once [start] has found one. */
    var cameraId: String? = null
        private set

    /** False when the phone reports no flash, or the camera permission has not been granted. */
    var available by mutableStateOf(false)
        private set

    var on by mutableStateOf(false)
        private set

    /** 1 on a flash with a single strength, which is most phones. */
    var maxLevel by mutableIntStateOf(1)
        private set

    var level by mutableIntStateOf(store.torchLevel)
        private set

    private val callback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(torchCameraId: String, enabled: Boolean) {
            if (torchCameraId == cameraId) on = enabled
        }

        override fun onTorchModeUnavailable(torchCameraId: String) {
            if (torchCameraId == cameraId) {
                on = false
                available = false
            }
        }
    }

    fun start() {
        val id = runCatching {
            manager?.cameraIdList?.firstOrNull { candidate ->
                manager.getCameraCharacteristics(candidate)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrNull()
        cameraId = id
        maxLevel = if (id == null) 1 else readMaxLevel(id)
        level = CapsuleControlMath.clampTorchLevel(level, maxLevel)
        available = id != null && CapsuleActions.canUseTorch(appContext)
        runCatching { manager?.registerTorchCallback(callback, handler) }
    }

    fun stop() {
        runCatching { manager?.unregisterTorchCallback(callback) }
    }

    /** Turn the torch on or off. A phone with strengths gets the one the person chose. */
    fun setTorch(wanted: Boolean) {
        val id = cameraId ?: return
        runCatching {
            when {
                !wanted -> manager?.setTorchMode(id, false)
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && maxLevel > 1 ->
                    manager?.turnOnTorchWithStrengthLevel(
                        id,
                        CapsuleControlMath.clampTorchLevel(level, maxLevel),
                    )
                else -> manager?.setTorchMode(id, true)
            }
        }
    }

    /** Change the strength, and apply it straight away if the torch is already lit. */
    fun setStrength(wanted: Int) {
        level = CapsuleControlMath.clampTorchLevel(wanted, maxLevel)
        store.updateTorchLevel(level)
        if (on) setTorch(true)
    }

    private fun readMaxLevel(id: String): Int = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            manager?.getCameraCharacteristics(id)
                ?.get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL)
                ?: 1
        } else {
            1
        }
    }.getOrDefault(1)
}
