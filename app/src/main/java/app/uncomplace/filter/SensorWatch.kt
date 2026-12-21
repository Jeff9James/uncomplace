package app.uncomplace.filter

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * The two sensor behaviours the filter has: shake to switch it off, and pocket mode, which puts
 * the veil up when the proximity sensor says the phone is covered.
 *
 * Both sensors are read by the service while it runs and released when it stops, so nothing here
 * costs anything when the filter is idle.
 */
class SensorWatch(
    context: Context,
    private val onShake: () -> Unit,
    private val onPocketChanged: (Boolean) -> Unit,
) : SensorEventListener {

    private val manager: SensorManager? = context.getSystemService(SensorManager::class.java)
    private val accelerometer: Sensor? = manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val proximity: Sensor? = manager?.getDefaultSensor(Sensor.TYPE_PROXIMITY)
    private var lastShakeAt = 0L
    private var lastPocket = false

    fun start(watchShake: Boolean, watchProximity: Boolean) {
        val service = manager ?: return
        if (watchShake) {
            accelerometer?.let { service.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
        }
        if (watchProximity) {
            proximity?.let { service.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
        }
    }

    fun stop() {
        manager?.unregisterListener(this)
        lastPocket = false
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> {
                val x = event.values.getOrNull(0) ?: return
                val y = event.values.getOrNull(1) ?: return
                val z = event.values.getOrNull(2) ?: return
                val magnitude = sqrt(x * x + y * y + z * z)
                val now = System.currentTimeMillis()
                // A shake is a spike well above gravity, not a slow tilt, and the cooldown keeps
                // one shake from firing a dozen times.
                if (abs(magnitude - SensorManager.GRAVITY_EARTH) > SHAKE_THRESHOLD &&
                    now - lastShakeAt > SHAKE_COOLDOWN_MS
                ) {
                    lastShakeAt = now
                    onShake()
                }
            }

            Sensor.TYPE_PROXIMITY -> {
                val value = event.values.getOrNull(0) ?: return
                val near = value < (proximity?.maximumRange ?: 5f).coerceAtLeast(1f)
                if (near != lastPocket) {
                    lastPocket = near
                    onPocketChanged(near)
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private companion object {
        /** Roughly a third of gravity beyond rest: a flick, not a tilt. */
        const val SHAKE_THRESHOLD = 3.2f
        const val SHAKE_COOLDOWN_MS = 1200L
    }
}
