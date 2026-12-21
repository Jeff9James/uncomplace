package app.uncomplace.data

import androidx.annotation.StringRes
import app.uncomplace.R
import org.json.JSONArray
import org.json.JSONObject

/**
 * The pie: a ring of slices that opens from a handle on the edge of the home screen.
 *
 * This is the launcher's answer to Pie (com.piyush.pie, "Sensu"), which draws the same ring over
 * every app through an accessibility service. A home screen cannot draw over other apps, so the
 * ring lives on the home screen itself: same handle, same swipe in, same slide-and-release, same
 * curved sliders. docs/ONE-HANDED.md records what of Pie's list is reproduced, approximated, and what a
 * launcher cannot do without that service.
 *
 * Everything here is data with a default on every field, the same contract as [Themeset]: a
 * setup that says `{}` still opens a working ring, an unknown field is reported rather than
 * rejected, and a number out of range is clamped. That is what lets a model write one.
 */
enum class OneHandedAction(
    val id: String,
    @StringRes val labelRes: Int,
    /**
     * The name the flow runner knows this action by, for the actions only an accessibility
     * service can perform. Null means the launcher does it itself.
     *
     * Serial 13's FlowAccessibilityService is the app's only accessibility service; the pie does
     * not bring its own. See [app.uncomplace.onehanded.OneHandedRuntime.run].
     */
    val global: String? = null,
) {
    FLASHLIGHT("flashlight", R.string.pie_action_flashlight),
    AUTO_ROTATE("auto-rotate", R.string.pie_action_auto_rotate),
    DO_NOT_DISTURB("do-not-disturb", R.string.pie_action_do_not_disturb),
    WIFI("wifi", R.string.pie_action_wifi),
    SETTINGS("settings", R.string.pie_action_settings),

    // The eight the accessibility service performs, in the order a thumb expects them.
    BACK("back", R.string.pie_action_back, "back"),
    HOME("home", R.string.pie_action_home, "home"),
    RECENTS("recents", R.string.pie_action_recents, "recents"),
    NOTIFICATIONS("notifications", R.string.pie_action_notifications, "notifications"),
    QUICK_SETTINGS("quick-settings", R.string.pie_action_quick_settings, "quickSettings"),
    POWER_MENU("power-menu", R.string.pie_action_power_menu, "powerDialog"),
    LOCK_SCREEN("lock-screen", R.string.pie_action_lock_screen, "lockScreen"),
    SCREENSHOT("screenshot", R.string.pie_action_screenshot, "screenshot"),
    ;

    companion object {
        fun of(id: String): OneHandedAction? = entries.firstOrNull { it.id == id }
    }
}

/** The sliders that can bend round the ring. Each one is a real system value, read and written. */
enum class OneHandedSlider(val id: String, @StringRes val labelRes: Int) {
    MEDIA_VOLUME("media-volume", R.string.pie_slider_media),
    RING_VOLUME("ring-volume", R.string.pie_slider_ring),
    ALARM_VOLUME("alarm-volume", R.string.pie_slider_alarm),
    BRIGHTNESS("brightness", R.string.pie_slider_brightness);

    companion object {
        fun of(id: String): OneHandedSlider? = entries.firstOrNull { it.id == id }
    }
}

enum class OneHandedSliceKind(val id: String) {
    APP("app"),
    ACTION("action"),
    SLIDER("slider"),
    RING("ring"),
    ;

    companion object {
        fun of(id: String): OneHandedSliceKind? = entries.firstOrNull { it.id == id }
    }
}

/**
 * One slice. [value] is the component for an app, the id for an action or slider, the ring id for
 * a ring. [label] is empty unless someone named the slice themselves; an app shows its own name
 * and an action its own label, so nothing on the ring is a word this file made up.
 *
 * [hold] is a second action id, run when the slice is held for a second before release. It is a
 * capability, not a paid feature: Pie sells it, this app does not.
 */
data class OneHandedSlice(
    val kind: OneHandedSliceKind,
    val value: String,
    val label: String = "",
    val hold: String = "",
) {
    fun toJson(): JSONObject = JSONObject()
        .put("kind", kind.id)
        .put("value", value)
        .also { json -> if (label.isNotBlank()) json.put("label", label) }
        .also { json -> if (hold.isNotBlank()) json.put("hold", hold) }

    companion object {
        fun fromJson(json: JSONObject): OneHandedSlice? {
            val kind = OneHandedSliceKind.of(json.optString("kind")) ?: return null
            val value = json.optString("value")
            if (value.isBlank()) return null
            return OneHandedSlice(
                kind = kind,
                value = value,
                label = json.optString("label"),
                hold = json.optString("hold"),
            )
        }
    }
}

enum class OneHandedRingKind(val id: String) {
    /** Slices are the ones written down. */
    STATIC("static"),

    /** Slices are the apps launched from here, most recent first, read when the ring opens. */
    RECENT("recent"),
    ;

    companion object {
        fun of(id: String): OneHandedRingKind? = entries.firstOrNull { it.id == id }
    }
}

/** A ring. [nameRes] is set for the rings that ship; a ring someone made carries [name]. */
data class OneHandedRing(
    val id: String,
    @StringRes val nameRes: Int = 0,
    val name: String = "",
    val kind: OneHandedRingKind = OneHandedRingKind.STATIC,
    val slices: List<OneHandedSlice> = emptyList(),
) {
    fun toJson(): JSONObject {
        val array = JSONArray()
        slices.forEach { array.put(it.toJson()) }
        return JSONObject()
            .put("id", id)
            .put("kind", kind.id)
            .put("name", name)
            .put("slices", array)
    }
}

enum class OneHandedSide(val id: String, @StringRes val labelRes: Int) {
    LEFT("left", R.string.pie_side_left),
    RIGHT("right", R.string.pie_side_right),
}

/**
 * The eight handle shapes. Pie sells "all eight handle shapes" with Pro; here they are a field,
 * so all eight are available and the ring's own handle can be any of them.
 */
enum class OneHandedShape(val id: String, @StringRes val labelRes: Int) {
    CAPSULE("capsule", R.string.pie_shape_capsule),
    LINE("line", R.string.pie_shape_line),
    DOT("dot", R.string.pie_shape_dot),
    NOTCH("notch", R.string.pie_shape_notch),
    TAB("tab", R.string.pie_shape_tab),
    CHEVRON("chevron", R.string.pie_shape_chevron),
    WEDGE("wedge", R.string.pie_shape_wedge),
    PILL("pill", R.string.pie_shape_pill),
}

/** How the ring is painted. Pie's "colour styles", reduced to what this launcher's own palette can honour. */
enum class OneHandedTheme(val id: String, @StringRes val labelRes: Int) {
    TONAL("tonal", R.string.pie_theme_tonal),
    AMOLED("amoled", R.string.pie_theme_amoled),
    CUSTOM("custom", R.string.pie_theme_custom),
}

data class OneHandedSetup(
    val enabled: Boolean = true,
    val side: OneHandedSide = OneHandedSide.RIGHT,
    val shape: OneHandedShape = OneHandedShape.CAPSULE,
    /** Handle length along the edge, in dp. */
    val handleLengthDp: Int = 132,
    /** Where along the edge the handle sits, 0 is the top of the usable band, 1 the bottom. */
    val handlePosition: Float = 0.5f,
    val handleOpacity: Float = 0.55f,
    /** Ring diameter and the empty hole in the middle, in dp. */
    val sizeDp: Int = 232,
    val holeDp: Int = 64,
    /** Space between slices, in degrees. */
    val gapDeg: Int = 3,
    /** How long the ring takes to reach full size. 0 is instant. */
    val speedMs: Int = 180,
    /** 0 off, 1 opens with a tick, 2 also ticks on each slice, 3 also on the choice. */
    val haptic: Int = 2,
    val sound: Boolean = true,
    val theme: OneHandedTheme = OneHandedTheme.TONAL,
    /** The custom colour, ARGB, used when [theme] is [OneHandedTheme.CUSTOM]. */
    val color: Int? = null,
    val primaryRingId: String = PRIMARY_RING_ID,
    val rings: List<OneHandedRing> = defaultRings(),
    val ignoredFields: List<String> = emptyList(),
) {
    fun ring(id: String): OneHandedRing? = rings.firstOrNull { it.id == id }

    fun toJson(): JSONObject {
        val array = JSONArray()
        rings.forEach { array.put(it.toJson()) }
        return JSONObject()
            .put("schemaVersion", SCHEMA_VERSION)
            .put("enabled", enabled)
            .put("handle", JSONObject()
                .put("side", side.id)
                .put("shape", shape.id)
                .put("lengthDp", handleLengthDp)
                .put("position", handlePosition.toDouble())
                .put("opacity", handleOpacity.toDouble()))
            .put("look", JSONObject()
                .put("sizeDp", sizeDp)
                .put("holeDp", holeDp)
                .put("gapDeg", gapDeg)
                .put("speedMs", speedMs)
                .put("haptic", haptic)
                .put("sound", sound)
                .put("theme", theme.id)
                .also { json -> color?.let { json.put("color", it) } })
            .put("primaryRing", primaryRingId)
            .put("rings", array)
    }

    companion object {
        const val SCHEMA_VERSION = 1
        const val PRIMARY_RING_ID = "primary"
        const val RECENT_RING_ID = "recent"
        const val TOGGLES_RING_ID = "toggles"
        const val SOUND_RING_ID = "sound"
        const val SYSTEM_RING_ID = "system"

        /** The most slices a ring can hold: past this the tiles overlap at the smallest size. */
        const val MAX_SLICES = 12

        /** How far the finger has to travel inward before the ring opens. */
        const val OPEN_DISTANCE_DP = 24

        /** The schema, in words a model can be handed, shipped in the app and in the repo. */
        val SCHEMA_DOC = """
            {
              "schemaVersion": 1,
              "enabled": true,
              "handle": {
                "side": "left | right",
                "shape": "capsule | line | dot | notch | tab | chevron | wedge | pill",
                "lengthDp": "64-240", "position": "0.0-1.0 along the edge",
                "opacity": "0.15-1.0"
              },
              "look": {
                "sizeDp": "160-320", "holeDp": "40-120, smaller than half the size",
                "gapDeg": "0-12", "speedMs": "0-400, 0 is instant",
                "haptic": "0-3", "sound": true,
                "theme": "tonal | amoled | custom", "color": "ARGB int, custom only"
              },
              "primaryRing": "the id of the ring the handle opens",
              "rings": [
                { "id": "string", "kind": "static | recent", "name": "string, optional",
                  "slices": [
                    { "kind": "app", "value": "com.example/.Main" },
                    { "kind": "action", "value": "flashlight | auto-rotate | do-not-disturb | wifi | settings" },
                    { "kind": "slider", "value": "media-volume | ring-volume | alarm-volume | brightness" },
                    { "kind": "ring", "value": "the id of another ring" },
                    { "kind": "action", "value": "flashlight", "hold": "do-not-disturb", "label": "optional" }
                  ] }
              ]
            }
        """.trimIndent()

        /** The ring the handle opens before anything is changed: eight slices, all of them real. */
        fun defaultRings(): List<OneHandedRing> = listOf(
            OneHandedRing(
                id = PRIMARY_RING_ID,
                nameRes = R.string.pie_ring_primary,
                slices = listOf(
                    OneHandedSlice(OneHandedSliceKind.SLIDER, OneHandedSlider.MEDIA_VOLUME.id),
                    OneHandedSlice(OneHandedSliceKind.ACTION, OneHandedAction.FLASHLIGHT.id),
                    OneHandedSlice(OneHandedSliceKind.ACTION, OneHandedAction.AUTO_ROTATE.id),
                    OneHandedSlice(OneHandedSliceKind.ACTION, OneHandedAction.DO_NOT_DISTURB.id),
                    OneHandedSlice(OneHandedSliceKind.ACTION, OneHandedAction.WIFI.id),
                    OneHandedSlice(OneHandedSliceKind.ACTION, OneHandedAction.SETTINGS.id),
                    OneHandedSlice(OneHandedSliceKind.RING, RECENT_RING_ID),
                    OneHandedSlice(OneHandedSliceKind.RING, SYSTEM_RING_ID),
                    OneHandedSlice(OneHandedSliceKind.SLIDER, OneHandedSlider.BRIGHTNESS.id),
                ),
            ),
            OneHandedRing(
                id = TOGGLES_RING_ID,
                nameRes = R.string.pie_ring_toggles,
                slices = listOf(
                    OneHandedSlice(OneHandedSliceKind.ACTION, OneHandedAction.FLASHLIGHT.id),
                    OneHandedSlice(OneHandedSliceKind.ACTION, OneHandedAction.AUTO_ROTATE.id),
                    OneHandedSlice(OneHandedSliceKind.ACTION, OneHandedAction.DO_NOT_DISTURB.id),
                    OneHandedSlice(OneHandedSliceKind.ACTION, OneHandedAction.WIFI.id),
                ),
            ),
            OneHandedRing(
                id = SOUND_RING_ID,
                nameRes = R.string.pie_ring_sound,
                slices = listOf(
                    OneHandedSlice(OneHandedSliceKind.SLIDER, OneHandedSlider.MEDIA_VOLUME.id),
                    OneHandedSlice(OneHandedSliceKind.SLIDER, OneHandedSlider.RING_VOLUME.id),
                    OneHandedSlice(OneHandedSliceKind.SLIDER, OneHandedSlider.ALARM_VOLUME.id),
                    OneHandedSlice(OneHandedSliceKind.SLIDER, OneHandedSlider.BRIGHTNESS.id),
                ),
            ),
            OneHandedRing(
                id = SYSTEM_RING_ID,
                nameRes = R.string.pie_ring_system,
                slices = listOf(
                    OneHandedSlice(OneHandedSliceKind.ACTION, OneHandedAction.BACK.id),
                    OneHandedSlice(OneHandedSliceKind.ACTION, OneHandedAction.RECENTS.id),
                    OneHandedSlice(OneHandedSliceKind.ACTION, OneHandedAction.NOTIFICATIONS.id),
                    OneHandedSlice(OneHandedSliceKind.ACTION, OneHandedAction.QUICK_SETTINGS.id),
                    OneHandedSlice(OneHandedSliceKind.ACTION, OneHandedAction.POWER_MENU.id),
                    OneHandedSlice(OneHandedSliceKind.ACTION, OneHandedAction.LOCK_SCREEN.id),
                    OneHandedSlice(OneHandedSliceKind.ACTION, OneHandedAction.SCREENSHOT.id),
                    OneHandedSlice(OneHandedSliceKind.ACTION, OneHandedAction.HOME.id),
                ),
            ),
            OneHandedRing(
                id = RECENT_RING_ID,
                nameRes = R.string.pie_ring_recent,
                kind = OneHandedRingKind.RECENT,
            ),
        )

        val Default = OneHandedSetup()

        fun fromJson(text: String, fallback: OneHandedSetup = Default): OneHandedSetup = runCatching {
            fromJson(JSONObject(text), fallback)
        }.getOrElse { fallback.copy(ignoredFields = listOf("unreadable json")) }

        fun fromJson(json: JSONObject, fallback: OneHandedSetup = Default): OneHandedSetup {
            val ignored = ArrayList<String>()
            val known = setOf("schemaVersion", "enabled", "handle", "look", "primaryRing", "rings")
            json.keys().forEach { key -> if (key !in known) ignored += key }

            val handle = json.optJSONObject("handle")
            val look = json.optJSONObject("look")
            val rings = readRings(json.optJSONArray("rings"), fallback.rings)
            val primary = json.optString("primaryRing").ifBlank { fallback.primaryRingId }
            val sizeDp = (look?.optInt("sizeDp") ?: fallback.sizeDp).coerceIn(160, 320)
            val holeDp = (look?.optInt("holeDp") ?: fallback.holeDp)
                .coerceIn(40, 120)
                // The hole can never eat the band the slices are drawn in.
                .coerceAtMost(sizeDp / 2 - 16)

            return OneHandedSetup(
                enabled = json.optBoolean("enabled", fallback.enabled),
                side = OneHandedSide.entries.firstOrNull { it.id == handle?.optString("side") }
                    ?: fallback.side,
                shape = OneHandedShape.entries.firstOrNull { it.id == handle?.optString("shape") }
                    ?: fallback.shape,
                handleLengthDp = (handle?.optInt("lengthDp") ?: fallback.handleLengthDp)
                    .coerceIn(64, 240),
                handlePosition = (handle?.optDouble("position")?.toFloat()
                    ?: fallback.handlePosition).coerceIn(0f, 1f),
                handleOpacity = (handle?.optDouble("opacity")?.toFloat()
                    ?: fallback.handleOpacity).coerceIn(0.15f, 1f),
                sizeDp = sizeDp,
                holeDp = holeDp,
                gapDeg = (look?.optInt("gapDeg") ?: fallback.gapDeg).coerceIn(0, 12),
                speedMs = (look?.optInt("speedMs") ?: fallback.speedMs).coerceIn(0, 400),
                haptic = (look?.optInt("haptic") ?: fallback.haptic).coerceIn(0, 3),
                sound = look?.optBoolean("sound") ?: fallback.sound,
                theme = OneHandedTheme.entries.firstOrNull { it.id == look?.optString("theme") }
                    ?: fallback.theme,
                color = if (look?.has("color") == true) look.optInt("color") else fallback.color,
                primaryRingId = if (rings.any { it.id == primary }) primary else rings.first().id,
                rings = rings,
                ignoredFields = ignored,
            )
        }

        /**
         * Rings as written, with the two rules that keep a setup usable: the list is never empty,
         * and a slice that cannot be read is dropped rather than turning the ring into nothing.
         */
        private fun readRings(array: JSONArray?, fallback: List<OneHandedRing>): List<OneHandedRing> {
            if (array == null || array.length() == 0) return fallback
            val rings = ArrayList<OneHandedRing>(array.length())
            for (index in 0 until array.length()) {
                val entry = array.optJSONObject(index) ?: continue
                val id = entry.optString("id").ifBlank { "ring-${index + 1}" }
                if (rings.any { it.id == id }) continue
                val slices = ArrayList<OneHandedSlice>()
                val sliceArray = entry.optJSONArray("slices")
                if (sliceArray != null) {
                    for (position in 0 until sliceArray.length()) {
                        sliceArray.optJSONObject(position)?.let { OneHandedSlice.fromJson(it) }?.let {
                            if (slices.size < MAX_SLICES) slices += it
                        }
                    }
                }
                rings += OneHandedRing(
                    id = id,
                    nameRes = builtInNameRes(id),
                    name = entry.optString("name"),
                    kind = OneHandedRingKind.of(entry.optString("kind")) ?: OneHandedRingKind.STATIC,
                    slices = slices,
                )
            }
            return rings.ifEmpty { fallback }
        }

        private fun builtInNameRes(id: String): Int = when (id) {
            PRIMARY_RING_ID -> R.string.pie_ring_primary
            RECENT_RING_ID -> R.string.pie_ring_recent
            TOGGLES_RING_ID -> R.string.pie_ring_toggles
            SYSTEM_RING_ID -> R.string.pie_ring_system
            SOUND_RING_ID -> R.string.pie_ring_sound
            else -> 0
        }
    }
}
