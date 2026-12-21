package app.uncomplace.capsule

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import android.view.Surface
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Row H6, Quick Notch Mirror.
 *
 * **What this is, and how it is known.** The vendor's only description is one line in the 2.2.0
 * release note, "Added Quick Notch Mirror", carried verbatim by the Play listing and by
 * quarkstudios.si. No page, review or developer post describes what it does. This builds the plain
 * reading of the name: a quick mirror, opened from the notch, using the front camera the notch is
 * cut around, so you can check yourself without opening the camera app and leaving it open
 * afterwards. It is marked inferred wherever it is described, so nobody mistakes it for the
 * vendor's own words.
 *
 * The preview is mirrored, which is what a mirror is: the sensor's image is flipped so moving your
 * head right moves the image right. It closes itself after the time set in the capsule settings,
 * because a camera left running is the one thing a quick check must not do.
 */
class CapsuleMirror(private val context: Context) {

    private val cameraManager: CameraManager? = context.getSystemService(CameraManager::class.java)
    private val handler = Handler(Looper.getMainLooper())

    private var device: CameraDevice? = null
    private var session: CameraCaptureSession? = null
    private var surface: Surface? = null
    private var texture: SurfaceTexture? = null

    /** What the preview is doing, so the card can say why it is blank instead of being blank. */
    var state by mutableStateOf(CapsuleMirrorState.Idle)
        private set

    /** A sentence for the person when [state] is [CapsuleMirrorState.Unavailable]. */
    var problem by mutableStateOf<String?>(null)
        private set

    /** Whether this phone can show a mirror at all: a front camera and the permission to use it. */
    fun available(): Boolean = frontCameraId() != null && hasPermission()

    private fun hasPermission(): Boolean =
        context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    private fun frontCameraId(): String? = runCatching {
        val manager = cameraManager ?: return null
        manager.cameraIdList.firstOrNull { id ->
            manager.getCameraCharacteristics(id)
                .get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_FRONT
        }
    }.getOrNull()

    /**
     * Called by the texture when it has a surface. Idempotent: a size change hands the same
     * surface back and the camera is not reopened for it.
     */
    fun attach(surfaceTexture: SurfaceTexture, width: Int, height: Int) {
        if (texture === surfaceTexture && session != null) return
        releaseSession()
        texture = surfaceTexture
        if (!hasPermission()) {
            state = CapsuleMirrorState.Unavailable
            problem = "The camera permission is not granted. Grant it on the capsule page."
            return
        }
        val id = frontCameraId()
        if (id == null) {
            state = CapsuleMirrorState.Unavailable
            problem = "This phone reports no front camera."
            return
        }
        previewSize(id)?.let { (previewWidth, previewHeight) ->
            surfaceTexture.setDefaultBufferSize(previewWidth, previewHeight)
        }
        val previewSurface = Surface(surfaceTexture)
        surface = previewSurface
        state = CapsuleMirrorState.Opening
        problem = null
        runCatching {
            cameraManager?.openCamera(id, openCallback(previewSurface), handler)
        }.onFailure {
            state = CapsuleMirrorState.Unavailable
            problem = "The camera could not be opened."
        }
    }

    /** Stop the camera and give it back. Called when the card closes and when the timer runs out. */
    fun close() {
        releaseSession()
        texture = null
        state = CapsuleMirrorState.Idle
        problem = null
    }

    private fun releaseSession() {
        runCatching { session?.close() }
        session = null
        runCatching { device?.close() }
        device = null
        runCatching { surface?.release() }
        surface = null
    }

    private fun openCallback(previewSurface: Surface) = object : CameraDevice.StateCallback() {
        override fun onOpened(camera: CameraDevice) {
            device = camera
            startSession(camera, previewSurface)
        }

        override fun onDisconnected(camera: CameraDevice) {
            camera.close()
            device = null
            state = CapsuleMirrorState.Unavailable
            problem = "The camera was taken by another app."
        }

        override fun onError(camera: CameraDevice, error: Int) {
            camera.close()
            device = null
            state = CapsuleMirrorState.Unavailable
            problem = "The camera reported an error."
        }
    }

    private fun startSession(camera: CameraDevice, previewSurface: Surface) {
        val request = runCatching {
            camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                addTarget(previewSurface)
            }.build()
        }.getOrNull()
        if (request == null) {
            state = CapsuleMirrorState.Unavailable
            problem = "The preview could not be built."
            return
        }
        runCatching {
            @Suppress("DEPRECATION")
            camera.createCaptureSession(
                listOf(previewSurface),
                object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(configured: CameraCaptureSession) {
                        session = configured
                        runCatching { configured.setRepeatingRequest(request, null, handler) }
                            .onSuccess { state = CapsuleMirrorState.Live }
                            .onFailure {
                                state = CapsuleMirrorState.Unavailable
                                problem = "The preview could not start."
                            }
                    }

                    override fun onConfigureFailed(failed: CameraCaptureSession) {
                        state = CapsuleMirrorState.Unavailable
                        problem = "The preview could not start."
                    }
                },
                handler,
            )
        }.onFailure {
            state = CapsuleMirrorState.Unavailable
            problem = "The preview could not start."
        }
    }

    /** The smallest preview that still looks like a person: 4:3, up to 960 px wide. */
    private fun previewSize(cameraId: String): Pair<Int, Int>? = runCatching {
        val map = cameraManager
            ?.getCameraCharacteristics(cameraId)
            ?.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val sizes = map?.getOutputSizes(SurfaceTexture::class.java) ?: return null
        val usable = sizes.filter { it.width <= 960 && it.height <= 960 }
        val pick = (usable.ifEmpty { sizes.toList() }).maxByOrNull { it.width * it.height }
        pick?.let { it.width to it.height }
    }.getOrNull()

    /**
     * The preview itself. The texture is flipped on the x axis, which is the difference between a
     * mirror and a window: without it, raising your right hand moves the image to the right, which
     * reads as wrong to everyone who has used a mirror.
     */
    @Composable
    fun Preview(modifier: Modifier = Modifier) {
        AndroidView(
            modifier = modifier,
            factory = { ctx ->
                TextureView(ctx).apply {
                    scaleX = -1f
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(
                            surfaceTexture: SurfaceTexture,
                            width: Int,
                            height: Int,
                        ) {
                            attach(surfaceTexture, width, height)
                        }

                        override fun onSurfaceTextureSizeChanged(
                            surfaceTexture: SurfaceTexture,
                            width: Int,
                            height: Int,
                        ) {
                            attach(surfaceTexture, width, height)
                        }

                        override fun onSurfaceTextureDestroyed(
                            surfaceTexture: SurfaceTexture,
                        ): Boolean {
                            close()
                            return true
                        }

                        override fun onSurfaceTextureUpdated(surfaceTexture: SurfaceTexture) = Unit
                    }
                }
            },
        )
    }
}

/** What the mirror is doing. [Unavailable] always carries a sentence in [CapsuleMirror.problem]. */
enum class CapsuleMirrorState { Idle, Opening, Live, Unavailable }
