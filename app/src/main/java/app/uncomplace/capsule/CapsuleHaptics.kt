package app.uncomplace.capsule

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** The four moments the capsule can buzz at. */
enum class CapsuleHapticEvent(val id: String, val label: String, val durationMs: Long) {
    Tap("tap", "A tap on the pill", 8L),
    Open("open", "The card opening", 12L),
    Close("close", "The card closing", 8L),
    Action("action", "An action running", 16L),
    ;

    companion object {
        fun fromId(id: String?): CapsuleHapticEvent =
            entries.firstOrNull { it.id == id } ?: Tap
    }
}

/**
 * How hard it buzzes. The amplitude is the real number handed to the vibrator, not a label:
 * [VibrationEffect.createOneShot] takes 1 to 255, and a phone without amplitude control falls
 * back to the duration alone, which is the best the platform offers there.
 */
enum class CapsuleHapticStrength(val id: String, val label: String, val amplitude: Int) {
    Light("light", "Light", 70),
    Medium("medium", "Medium", 140),
    Strong("strong", "Strong", 255),
    ;

    companion object {
        fun fromId(id: String?): CapsuleHapticStrength =
            entries.firstOrNull { it.id == id } ?: Medium
    }
}

/**
 * Row H5: the vibration settings, actually played.
 *
 * The rules live in [CapsuleLookSettings] (`buzzes`), so a test can check them without a device;
 * this class only talks to the vibrator. A phone with no vibrator, or one where the person turned
 * haptics off, is silently fine: a gesture still runs its action.
 */
class CapsuleHaptics(context: Context) {

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Vibrator::class.java)
    }

    /** False on a phone with no vibration motor, which the settings page says rather than hides. */
    fun available(): Boolean = runCatching { vibrator?.hasVibrator() == true }.getOrDefault(false)

    /** Play [event], unless the person turned it off or there is nothing to play it on. */
    fun play(event: CapsuleHapticEvent, look: CapsuleLookSettings) {
        if (!look.buzzes(event)) return
        val device = vibrator ?: return
        val strength = look.hapticStrength
        val effect = effectFor(event, strength)
        runCatching { device.vibrate(effect) }
    }

    /** The settings page plays this so a strength can be felt before it is chosen. */
    fun preview(strength: CapsuleHapticStrength) {
        val device = vibrator ?: return
        runCatching { device.vibrate(effectFor(CapsuleHapticEvent.Tap, strength)) }
    }

    private fun effectFor(
        event: CapsuleHapticEvent,
        strength: CapsuleHapticStrength,
    ): VibrationEffect {
        // A stronger setting is a little longer as well as harder: amplitude alone is not felt on
        // phones whose motor ignores it, and the difference has to survive that.
        val millis = when (strength) {
            CapsuleHapticStrength.Light -> event.durationMs
            CapsuleHapticStrength.Medium -> event.durationMs + 4
            CapsuleHapticStrength.Strong -> event.durationMs + 8
        }
        return VibrationEffect.createOneShot(millis, strength.amplitude)
    }
}
