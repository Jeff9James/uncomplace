package app.uncomplace.onehanded

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlin.math.roundToInt

/**
 * The ring's ticks, at a strength the person sets rather than one of four types.
 *
 * `performHapticFeedback` can only choose between the system's own effects: light, medium and
 * heavy are three fixed amplitudes that belong to the phone's firmware, not to the app. A vibrator
 * driven directly takes an amplitude from 1 to 255, which is what makes a slider possible, and it
 * takes a duration, which is what makes the three moments the ring ticks at different at all.
 *
 * Falls back to the system's own feedback when the phone has no vibrator or refuses amplitude
 * control, which is why [tick] returns whether it did anything.
 */
object OneHandedHaptics {

    /** How long each of the ring's three moments buzzes, in milliseconds. */
    fun durationFor(level: Int): Long = when (level) {
        1 -> 10L
        2 -> 8L
        3 -> 18L
        else -> 8L
    }

    /**
     * One tick at [amplitudePercent] of the phone's own maximum, or false when this phone cannot
     * do it and the caller should fall back to the system's feedback.
     */
    fun tick(context: Context, amplitudePercent: Int, level: Int): Boolean {
        val vibrator = vibrator(context) ?: return false
        if (!vibrator.hasVibrator()) return false
        val amplitude = (amplitudePercent.coerceIn(0, 100) / 100f * 255f).roundToInt()
        // Zero is a real setting: it is what "off" means once the strength is a number.
        if (amplitude <= 0) return false
        if (!vibrator.hasAmplitudeControl()) return false
        return runCatching {
            vibrator.vibrate(
                VibrationEffect.createOneShot(
                    durationFor(level),
                    amplitude.coerceIn(1, 255),
                ),
            )
            true
        }.getOrDefault(false)
    }

    /** The default vibrator, through the manager on Android 12 and up where the old service is gone. */
    private fun vibrator(context: Context): Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }
}
