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
    PRIVACY_VEIL("privacy-veil", R.string.pie_action_privacy_veil),

    // The eight the accessibility service performs, in the order a thumb expects them.
    BACK("back", R.string.pie_action_back, "back"),
    HOME("home", R.string.pie_action_home, "home"),
    RECENTS("recents", R.string.pie_action_recents, "recents"),
    NOTIFICATIONS("notifications", R.string.pie_action_notifications, "notifications"),
    QUICK_SETTINGS("quick-settings", R.string.pie_action_quick_settings, "quickSettings"),
    POWER_MENU("power-menu", R.string.pie_action_power_menu, "powerDialog"),
    LOCK_SCREEN("lock-screen", R.string.pie_action_lock_screen, "lockScreen"),
    SCREENSHOT("screenshot", R.string.pie_action_screenshot, "screenshot"),

    // The rest of the catalog. None of these is a global action and none of them is done here:
    // each one goes through app.uncomplace.pie.OneHandedRun, which performs it with a public API,
    // sends the person to the single grant it needs, or says this phone cannot do it. The order
    // the picker offers them in lives in OneHandedCatalog, not in this list.

    // Scrolling and rotation, through the app's own flow runner.
    SCROLL_DOWN("scroll-down", R.string.onehanded_action_scroll_down),
    SCROLL_UP("scroll-up", R.string.onehanded_action_scroll_up),
    // A page at a time, and the ends of a list. All four are the same swipe as the two above,
    // only longer or repeated; FlowScroll holds the distances and FlowRunner dispatches them.
    PAGE_DOWN("page-down", R.string.onehanded_action_page_down),
    PAGE_UP("page-up", R.string.onehanded_action_page_up),
    SCROLL_BOTTOM("scroll-bottom", R.string.onehanded_action_scroll_bottom),
    SCROLL_TOP("scroll-top", R.string.onehanded_action_scroll_top),

    // Two more the ring can do without reading the screen: the display's timeout, and the
    // notifications the app's own listener can already see and cancel.
    SCREEN_TIMEOUT("screen-timeout", R.string.onehanded_action_screen_timeout),
    CLEAR_NOTIFICATIONS("clear-notifications", R.string.onehanded_action_clear_notifications),

    // The app the ring is drawn over. Unlike an app launch, none of these carries a target: which
    // app it means is worked out when the slice is pressed, from the same usage-access answer the
    // current-app slice shows, so one slice works over every app instead of needing one per app.
    SPLIT_SCREEN("split-screen", R.string.onehanded_action_split_screen, "splitScreen"),
    APP_INFO_CURRENT("app-info-current", R.string.onehanded_action_app_info_current),
    APP_NOTIFICATIONS_CURRENT("app-notifications-current", R.string.onehanded_action_app_notifications_current),
    ROTATE_PORTRAIT("rotate-portrait", R.string.onehanded_action_rotate_portrait),
    ROTATE_LANDSCAPE("rotate-landscape", R.string.onehanded_action_rotate_landscape),
    ROTATE_AUTO("rotate-auto", R.string.onehanded_action_rotate_auto),

    // Media transport, through the capsule's action set.
    PLAY_PAUSE("play-pause", R.string.onehanded_action_play_pause),
    NEXT_TRACK("next-track", R.string.onehanded_action_next_track),
    PREVIOUS_TRACK("previous-track", R.string.onehanded_action_previous_track),
    STOP_MEDIA("stop-media", R.string.onehanded_action_stop_media),
    FAST_FORWARD("fast-forward", R.string.onehanded_action_fast_forward),
    REWIND("rewind", R.string.onehanded_action_rewind),

    // Toggles and the panels that stand in for them.
    ADAPTIVE_BRIGHTNESS("adaptive-brightness", R.string.onehanded_action_adaptive_brightness),
    RINGER_NORMAL("ringer-normal", R.string.onehanded_action_ringer_normal),
    RINGER_VIBRATE("ringer-vibrate", R.string.onehanded_action_ringer_vibrate),
    RINGER_SILENT("ringer-silent", R.string.onehanded_action_ringer_silent),
    VOLUME_UP("volume-up", R.string.onehanded_action_volume_up),
    VOLUME_DOWN("volume-down", R.string.onehanded_action_volume_down),
    BRIGHTNESS_UP("brightness-up", R.string.onehanded_action_brightness_up),
    BRIGHTNESS_DOWN("brightness-down", R.string.onehanded_action_brightness_down),
    VOLUME_PANEL("volume-panel", R.string.onehanded_action_volume_panel),
    INTERNET_PANEL("internet-panel", R.string.onehanded_action_internet_panel),
    NFC_PANEL("nfc-panel", R.string.onehanded_action_nfc_panel),
    CAST("cast", R.string.onehanded_action_cast),
    BLUETOOTH("bluetooth", R.string.onehanded_action_bluetooth),
    LOCATION("location", R.string.onehanded_action_location),
    AIRPLANE("airplane", R.string.onehanded_action_airplane),
    HOTSPOT("hotspot", R.string.onehanded_action_hotspot),

    // The apps every phone has, found by the category Android reserves for them, so nothing here
    // names a package.
    CAMERA("camera", R.string.onehanded_action_camera),
    DIALER("dialer", R.string.onehanded_action_dialer),
    ALARMS("alarms", R.string.onehanded_action_alarms),
    TIMERS("timers", R.string.onehanded_action_timers),
    VOICE_ASSISTANT("voice-assistant", R.string.onehanded_action_voice_assistant),
    WEB_SEARCH("web-search", R.string.onehanded_action_web_search),
    APP_CALCULATOR("app-calculator", R.string.onehanded_action_app_calculator),
    APP_CALENDAR("app-calendar", R.string.onehanded_action_app_calendar),
    APP_CONTACTS("app-contacts", R.string.onehanded_action_app_contacts),
    APP_EMAIL("app-email", R.string.onehanded_action_app_email),
    APP_GALLERY("app-gallery", R.string.onehanded_action_app_gallery),
    APP_MAPS("app-maps", R.string.onehanded_action_app_maps),
    APP_MARKET("app-market", R.string.onehanded_action_app_market),
    APP_MESSAGING("app-messaging", R.string.onehanded_action_app_messaging),
    APP_MUSIC("app-music", R.string.onehanded_action_app_music),

    // Settings pages, every one of them a documented Android intent.
    BATTERY("battery", R.string.onehanded_action_battery),
    BATTERY_SAVER("battery-saver", R.string.onehanded_action_battery_saver),
    DISPLAY("display", R.string.onehanded_action_display),
    NIGHT_LIGHT("night-light", R.string.onehanded_action_night_light),
    SOUND("sound", R.string.onehanded_action_sound),
    APPS("apps", R.string.onehanded_action_apps),
    NOTIFICATION_SETTINGS("notification-settings", R.string.onehanded_action_notification_settings),
    NETWORK("network", R.string.onehanded_action_network),
    STORAGE("storage", R.string.onehanded_action_storage),
    ACCESSIBILITY("accessibility", R.string.onehanded_action_accessibility),
    LANGUAGE("language", R.string.onehanded_action_language),
    KEYBOARD("keyboard", R.string.onehanded_action_keyboard),
    PRIVACY("privacy", R.string.onehanded_action_privacy),
    SECURITY("security", R.string.onehanded_action_security),
    ACCOUNTS("accounts", R.string.onehanded_action_accounts),
    DATE_TIME("date-time", R.string.onehanded_action_date_time),
    ABOUT("about", R.string.onehanded_action_about),
    DEVELOPER("developer", R.string.onehanded_action_developer),
    HOME_APP("home-app", R.string.onehanded_action_home_app),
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
    BRIGHTNESS("brightness", R.string.pie_slider_brightness),

    /** Torch strength, on the phones that report levels. A phone without them says so. */
    FLASHLIGHT_STRENGTH("flashlight-strength", R.string.onehanded_slider_flashlight_strength),

    /** How far into the song the media session is. Writing it seeks. */
    SONG_POSITION("song-position", R.string.onehanded_slider_song_position);

    companion object {
        fun of(id: String): OneHandedSlider? = entries.firstOrNull { it.id == id }
    }
}

enum class OneHandedSliceKind(val id: String) {
    APP("app"),
    ACTION("action"),
    SLIDER("slider"),
    RING("ring"),

    /**
     * The live content: what is playing, what is next in the calendar, which app is in front, and
     * where the track has got to. They carry no value of their own: what they show is read when
     * the ring opens, never written into the setup.
     */
    NOW_PLAYING("now-playing"),
    CALENDAR("calendar"),
    CURRENT_APP("current-app"),
    SONG_POSITION("song-position"),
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
 * [hold] is what a hold on the slice runs: a target written by [OneHandedHolds], which is an
 * action, an app, another ring, or the app's own info page. A bare action id is still read as an
 * action, so a setup written before targets existed keeps working. It is a capability, not a paid
 * feature: Pie sells it, this app does not.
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

/** Which live sources a ring actually asked for, so it never reads what it will not draw. */
data class OneHandedNeeds(
    val nowPlaying: Boolean = false,
    val calendar: Boolean = false,
    val foreground: Boolean = false,
    val position: Boolean = false,
    /** The whole phone's recent apps, which is a usage-access read of its own. */
    val recent: Boolean = false,
) {
    val any: Boolean get() = nowPlaying || calendar || foreground || position || recent

    /** The position follows the session, so it needs the clock as well as the track. */
    val followsTheSession: Boolean get() = nowPlaying || position

    companion object {

        /** Which sources a ring actually asked for, from the kinds of the slices it holds. */
        fun of(ring: OneHandedRing): OneHandedNeeds {
            if (ring.kind == OneHandedRingKind.RECENT) return OneHandedNeeds(recent = true)
            val kinds = ring.slices.map { it.kind }.toSet()
            return OneHandedNeeds(
                nowPlaying = OneHandedSliceKind.NOW_PLAYING in kinds,
                calendar = OneHandedSliceKind.CALENDAR in kinds,
                foreground = OneHandedSliceKind.CURRENT_APP in kinds,
                position = OneHandedSliceKind.SONG_POSITION in kinds,
            )
        }
    }
}

/**
 * A ring. [nameRes] is set for the rings that ship; a ring someone made carries [name].
 *
 * [hold] is what a hold on the ring's own centre runs, in the same form as [OneHandedSlice.hold]: a
 * ring is a group, and a group gets a second action of its own.
 */
data class OneHandedRing(
    val id: String,
    @StringRes val nameRes: Int = 0,
    val name: String = "",
    val kind: OneHandedRingKind = OneHandedRingKind.STATIC,
    val slices: List<OneHandedSlice> = emptyList(),
    val hold: String = "",
) {
    fun toJson(): JSONObject {
        val array = JSONArray()
        slices.forEach { array.put(it.toJson()) }
        return JSONObject()
            .put("id", id)
            .put("kind", kind.id)
            .put("name", name)
            .put("slices", array)
            .also { json -> if (hold.isNotBlank()) json.put("hold", hold) }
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
    /**
     * A half disc against the edge. It is the default because it is the shape a thumb finds
     * without looking: the curve is the target and the edge is the line it sits on. Capsule was
     * the default before this existed, and a setup written then is moved to this one - see
     * [OneHandedSetup.fromJson].
     */
    SEMICIRCLE("semicircle", R.string.pie_shape_semicircle),
    CAPSULE("capsule", R.string.pie_shape_capsule),
    LINE("line", R.string.pie_shape_line),
    DOT("dot", R.string.pie_shape_dot),
    NOTCH("notch", R.string.pie_shape_notch),
    TAB("tab", R.string.pie_shape_tab),
    CHEVRON("chevron", R.string.pie_shape_chevron),
    WEDGE("wedge", R.string.pie_shape_wedge),
    PILL("pill", R.string.pie_shape_pill),
}

/**
 * The ring's own cues. Generated rather than shipped: see [app.uncomplace.onehanded.OneHandedSounds].
 *
 * Off is the [OneHandedSetup.sound] switch, not a set, so a setup written before there were sets
 * keeps meaning what it said.
 */
enum class OneHandedSound(val id: String, @StringRes val labelRes: Int) {
    SOFT("soft", R.string.pie_sound_soft),
    CLICK("click", R.string.pie_sound_click),
    WOOD("wood", R.string.pie_sound_wood),
    ;

    companion object {
        fun of(id: String): OneHandedSound? = entries.firstOrNull { it.id == id }
    }
}

/** How the ring is painted. Pie's "colour styles", reduced to what this launcher's own palette can honour. */
enum class OneHandedTheme(val id: String, @StringRes val labelRes: Int) {
    TONAL("tonal", R.string.pie_theme_tonal),
    AMOLED("amoled", R.string.pie_theme_amoled),

    /**
     * The colours of the wallpaper that is up, read from the phone's own wallpaper service.
     *
     * Not the phone's Material You scheme: that is the system's opinion of the wallpaper, and it
     * is only available on Android 12 and later. This reads the wallpaper's own dominant colours,
     * so the ring is the same palette as the picture behind it on every phone from Android 8.1.
     * Falls back to [TONAL] on a phone that cannot answer, which is the honest result rather than
     * a guess.
     */
    WALLPAPER("wallpaper", R.string.pie_theme_wallpaper),
    CUSTOM("custom", R.string.pie_theme_custom),
}

data class OneHandedSetup(
    val enabled: Boolean = true,
    val side: OneHandedSide = OneHandedSide.RIGHT,
    val shape: OneHandedShape = OneHandedShape.SEMICIRCLE,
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

    /**
     * How strong the tick is, as a percentage of the phone's own maximum.
     *
     * The four types above decide *when* the ring ticks; this decides how hard. It is a real
     * amplitude handed to the vibrator, not one of the system's three fixed effects, so it works
     * on the phones that expose amplitude control and falls back to the system's own feedback on
     * the ones that do not.
     */
    val hapticAmplitude: Int = 60,
    val sound: Boolean = false,
    /** Which of the three cues plays, when [sound] is on. */
    val soundSet: OneHandedSound = OneHandedSound.SOFT,
    val theme: OneHandedTheme = OneHandedTheme.TONAL,

    /**
     * The ring's form, which is a different axis from the colour style above.
     * [OneHandedRingTheme.EXPRESSIVE] is the ring as it has always been drawn, so a setup saved
     * before this field existed renders exactly as it did.
     */
    val ringTheme: OneHandedRingTheme = OneHandedRingTheme.EXPRESSIVE,
    /** The custom colour, ARGB, used when [theme] is [OneHandedTheme.CUSTOM]. */
    val color: Int? = null,
    val primaryRingId: String = PRIMARY_RING_ID,
    /**
     * The ring drawn around the slices, by id, or "" for none. Sensu calls this the outer ring:
     * a second ring of buttons outside the first, so a ring of eight apps can carry eight actions
     * without either of them getting smaller.
     */
    val outerRingId: String = "",
    /**
     * Whether the slices are spread along the edge instead of round a circle.
     *
     * A circle has to fit on the screen and stay under the thumb, which caps how many slices it
     * can hold before they are too small to hit. Filled to the edge, the ring is an arc whose
     * chord is the whole edge, so the slices are spaced along the height of the phone and the
     * thumb never travels far from where it already is.
     */
    val edgeFill: Boolean = false,
    val rings: List<OneHandedRing> = defaultRings(),
    /** Packages the ring stays shut in. Read by [OneHandedStepAside]. */
    val stepAside: List<String> = emptyList(),

    /**
     * Whether the ring is drawn by the accessibility service over whatever app is in front.
     *
     * Off by default: the home-screen layer is what a launcher can do with no permission at all,
     * and it keeps working when this is off or the service is not running. Turning it on is what
     * asks for the service.
     */
    val overAnyApp: Boolean = false,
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
                .put("hapticAmplitude", hapticAmplitude)
                .put("sound", sound)
                .put("soundSet", soundSet.id)
                .put("theme", theme.id)
                .put("ringTheme", ringTheme.id)
                .put("edgeFill", edgeFill)
                .also { json -> color?.let { json.put("color", it) } })
            .put("primaryRing", primaryRingId)
            .put("outerRing", outerRingId)
            .put("stepAside", JSONArray(stepAside))
            .put("overAnyApp", overAnyApp)
            .put("rings", array)
    }

    companion object {
        const val SCHEMA_VERSION = 2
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
                "shape": "semicircle | capsule | line | dot | notch | tab | chevron | wedge | pill",
                "lengthDp": "64-240", "position": "0.0-1.0 along the edge",
                "opacity": "0.15-1.0"
              },
              "look": {
                "sizeDp": "160-320", "holeDp": "40-120, smaller than half the size",
                "gapDeg": "0-12", "speedMs": "0-400, 0 is instant",
                "haptic": "0-3, when the ring ticks",
                "hapticAmplitude": "1-100, how hard it ticks",
                "sound": false, "soundSet": "soft | click | wood",
                "theme": "tonal | amoled | custom", "color": "ARGB int, custom only",
                "ringTheme": "expressive | glass | monolith | retro, the ring's form"
              },
              "primaryRing": "the id of the ring the handle opens",
              "outerRing": "the id of a ring drawn around the slices, or empty for none",
              "edgeFill": "true spreads the slices along the edge instead of round a circle",
              "stepAside": ["com.example.game", "the packages the ring stays shut in"],
              "overAnyApp": "false keeps the ring on the home screen; true draws it over any app",
              "rings": [
                { "id": "string", "kind": "static | recent", "name": "string, optional",
                  "hold": "what a hold on the ring's centre runs",
                  "slices": [
                    { "kind": "app", "value": "com.example/.Main" },
                    { "kind": "action", "value": "any action id; docs/ONE-HANDED-ACTIONS.md lists all 74" },
                    { "kind": "slider", "value": "media-volume | ring-volume | alarm-volume | brightness" },
                    { "kind": "ring", "value": "the id of another ring" },
                    { "kind": "action", "value": "flashlight", "hold": "action:do-not-disturb", "label": "optional" }
                  ] }
              ],
              "hold targets": "action:<id> | app:<flattened component> | ring:<ring id> | appinfo"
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
            val known = setOf(
                "schemaVersion",
                "enabled",
                "handle",
                "look",
                "primaryRing",
                "outerRing",
                "edgeFill",
                "stepAside",
            "overAnyApp",
                "rings",
            )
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
                shape = readShape(handle?.optString("shape"), json.optInt("schemaVersion", 1), fallback.shape),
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
                hapticAmplitude = (look?.optInt("hapticAmplitude") ?: fallback.hapticAmplitude)
                    .coerceIn(0, 100),
                sound = look?.optBoolean("sound") ?: fallback.sound,
                soundSet = OneHandedSound.of(look?.optString("soundSet").orEmpty())
                    ?: fallback.soundSet,
                theme = OneHandedTheme.entries.firstOrNull { it.id == look?.optString("theme") }
                    ?: fallback.theme,
                ringTheme = OneHandedRingTheme.fromId(
                    look?.optString("ringTheme")?.ifBlank { null } ?: fallback.ringTheme.id,
                ),
                color = if (look?.has("color") == true) look.optInt("color") else fallback.color,
                primaryRingId = if (rings.any { it.id == primary }) primary else rings.first().id,
                outerRingId = json.optString("outerRing").takeIf { id -> rings.any { it.id == id } }
                    ?: "",
                // Written either at the top level or inside "look"; the top level wins, so a
                // setup written before the layout row existed still reads its own look block.
                edgeFill = json.optBoolean(
                    "edgeFill",
                    look?.optBoolean("edgeFill", fallback.edgeFill) ?: fallback.edgeFill,
                ),
                rings = rings,
                stepAside = readStrings(json.optJSONArray("stepAside")),
                overAnyApp = json.optBoolean("overAnyApp", fallback.overAnyApp),
                ignoredFields = ignored,
            )
        }

        /** A plain list of strings, with blank entries dropped rather than kept as holes. */
        private fun readStrings(array: JSONArray?): List<String> {
            if (array == null) return emptyList()
            return (0 until array.length())
                .mapNotNull { index -> array.optString(index).trim().ifEmpty { null } }
                .distinct()
        }

        /**
         * The handle shape, with the one migration this schema has had.
         *
         * Capsule was the default until the semicircle existed. A setup written before version 2
         * and still saying capsule never chose it, so it gets the semicircle; a setup written
         * after does, and keeps whatever it says.
         */
        private fun readShape(
            id: String?,
            version: Int,
            fallback: OneHandedShape,
        ): OneHandedShape {
            val written = OneHandedShape.entries.firstOrNull { it.id == id } ?: fallback
            if (version < 2 && written == OneHandedShape.CAPSULE) return OneHandedShape.SEMICIRCLE
            return written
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
                    hold = entry.optString("hold"),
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
