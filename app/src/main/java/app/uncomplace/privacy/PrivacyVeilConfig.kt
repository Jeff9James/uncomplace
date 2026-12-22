package app.uncomplace.privacy

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

/**
 * The privacy veil: fine horizontal black stripes over the whole screen.
 *
 * Straight on, the gaps between the stripes show the screen. From the side the black lines cover
 * the lit pixels, so the screen greys out for anyone looking across at it. It is an approximation
 * of an angle-limited panel, not the panel itself: the real thing is the black matrix in the
 * display, which no app can reach. It works best between roughly 30 and 60 degrees off axis.
 */
data class PrivacyVeilConfig(
    val enabled: Boolean = false,
    /** How many dp between one black stripe and the next. Small pitch blocks at a shallow angle. */
    val pitchDp: Float = PrivacyVeil.DEFAULT_PITCH_DP,
    /** How much of each pitch is black, 0 to 1. */
    val opacity: Float = PrivacyVeil.DEFAULT_OPACITY,
    /** The angle the stripes are meant to block at, 10 to 90 degrees. Maps to the pitch. */
    val blockingAngle: Int = PrivacyVeil.DEFAULT_ANGLE,
    /**
     * Apps where the veil lifts by itself. He picks them; with none picked the veil behaves as a
     * plain on/off switch. It needs usage access to know what is in front.
     */
    val autoApps: List<String> = emptyList(),
) {
    fun normalised(): PrivacyVeilConfig = copy(
        pitchDp = PrivacyVeil.pitchFor(blockingAngle),
        opacity = opacity.coerceIn(0f, 1f),
        blockingAngle = blockingAngle.coerceIn(PrivacyVeil.MIN_ANGLE, PrivacyVeil.MAX_ANGLE),
    )
}

/** The one place that turns a blocking angle into a stripe pitch, so the page and the view agree. */
object PrivacyVeil {
    const val MIN_ANGLE = 10
    const val MAX_ANGLE = 90
    const val DEFAULT_ANGLE = 45
    const val DEFAULT_OPACITY = 0.6f
    const val DEFAULT_PITCH_DP = 6f
    const val MIN_PITCH_DP = 2f
    const val MAX_PITCH_DP = 18f

    /**
     * A shallow angle needs a fine pitch: the stripes have to hide the pixels from a viewer who is
     * only slightly off axis. Ninety degrees means "block almost never", which is the widest pitch.
     */
    fun pitchFor(angle: Int): Float {
        val clamped = angle.coerceIn(MIN_ANGLE, MAX_ANGLE)
        val t = (clamped - MIN_ANGLE).toFloat() / (MAX_ANGLE - MIN_ANGLE)
        return MIN_PITCH_DP + t * (MAX_PITCH_DP - MIN_PITCH_DP)
    }

    fun angleFor(pitchDp: Float): Int {
        val t = (pitchDp.coerceIn(MIN_PITCH_DP, MAX_PITCH_DP) - MIN_PITCH_DP) /
            (MAX_PITCH_DP - MIN_PITCH_DP)
        return (MIN_ANGLE + t * (MAX_ANGLE - MIN_ANGLE)).toInt()
    }
}

object PrivacyVeilCodec {
    fun decode(raw: String?): PrivacyVeilConfig {
        if (raw.isNullOrBlank()) return PrivacyVeilConfig()
        return runCatching {
            val json = JSONObject(raw)
            PrivacyVeilConfig(
                enabled = json.optBoolean("enabled", false),
                pitchDp = json.optDouble("pitchDp", PrivacyVeil.DEFAULT_PITCH_DP.toDouble()).toFloat(),
                opacity = json.optDouble("opacity", PrivacyVeil.DEFAULT_OPACITY.toDouble()).toFloat(),
                blockingAngle = json.optInt("blockingAngle", PrivacyVeil.DEFAULT_ANGLE),
                autoApps = runCatching {
                    val array = json.optJSONArray("autoApps") ?: org.json.JSONArray()
                    (0 until array.length()).mapNotNull { array.optString(it).ifBlank { null } }
                }.getOrDefault(emptyList()),
            ).normalised()
        }.getOrDefault(PrivacyVeilConfig())
    }

    fun encode(config: PrivacyVeilConfig): String = JSONObject()
        .put("enabled", config.enabled)
        .put("pitchDp", config.pitchDp.toDouble())
        .put("opacity", config.opacity.toDouble())
        .put("blockingAngle", config.blockingAngle)
        .put("autoApps", org.json.JSONArray(config.autoApps))
        .toString()
}

class PrivacyVeilStore(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var config: PrivacyVeilConfig = PrivacyVeilCodec.decode(prefs.getString(KEY, null))
        private set

    fun update(transform: (PrivacyVeilConfig) -> PrivacyVeilConfig): PrivacyVeilConfig {
        val next = transform(config).normalised()
        config = next
        prefs.edit().putString(KEY, PrivacyVeilCodec.encode(next)).apply()
        return next
    }

    companion object {
        const val PREFS = "uncomplace.privacy"
        private const val KEY = "veil"

        fun read(context: Context): PrivacyVeilConfig = PrivacyVeilCodec.decode(
            context.applicationContext
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY, null),
        )
    }
}
