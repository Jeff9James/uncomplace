package app.uncomplace.json

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper

/**
 * The accelerometer and the step counter, as the two numbers a JSON screen can show.
 *
 * Both sensors report by callback, so the last value is kept here and read when a screen draws.
 * The listeners are registered once and only while a document that asked for them is on screen;
 * a phone without a step counter answers null rather than a zero, and a missing activity
 * recognition grant answers null too, which is why the numbers are nullable all the way up.
 */
object LiveSensors {

    @Volatile private var steps: Int? = null
    @Volatile private var acceleration: Float? = null
    @Volatile private var light: Float? = null
    private var registered = false

    private val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            when (event.sensor.type) {
                Sensor.TYPE_STEP_COUNTER -> steps = event.values.firstOrNull()?.toInt()
                Sensor.TYPE_LIGHT -> light = event.values.firstOrNull()
                Sensor.TYPE_ACCELEROMETER -> {
                    val x = event.values.getOrNull(0) ?: 0f
                    val y = event.values.getOrNull(1) ?: 0f
                    val z = event.values.getOrNull(2) ?: 0f
                    acceleration = kotlin.math.sqrt(x * x + y * y + z * z)
                }
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    /** Register once. A phone that has neither sensor simply never fills a value in. */
    fun start(context: Context) {
        if (registered) return
        val manager = context.getSystemService(SensorManager::class.java) ?: return
        val handler = Handler(Looper.getMainLooper())
        val accelerometer = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val stepCounter = manager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        val lightSensor = manager.getDefaultSensor(Sensor.TYPE_LIGHT)
        if (accelerometer == null && stepCounter == null && lightSensor == null) return
        runCatching {
            accelerometer?.let {
                manager.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI, handler)
            }
            stepCounter?.let {
                manager.registerListener(listener, it, SensorManager.SENSOR_DELAY_NORMAL, handler)
            }
            lightSensor?.let {
                manager.registerListener(listener, it, SensorManager.SENSOR_DELAY_NORMAL, handler)
            }
            registered = true
        }
    }

    fun readings(): LiveReadings =
        LiveReadings(steps = steps, acceleration = acceleration, lightLux = light)
}
