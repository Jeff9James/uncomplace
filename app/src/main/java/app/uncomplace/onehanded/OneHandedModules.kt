package app.uncomplace.onehanded

import androidx.annotation.StringRes
import app.uncomplace.R
import app.uncomplace.data.OneHandedNeeds

/**
 * The three live modules: what is playing, what is coming up, and the app in front.
 *
 * Sensu calls these modules and sells them. Here they are rings like any other, opened by the
 * slice that named them, with one difference: their slices are not written down in the setup.
 * They are read when the ring opens, from the phone, because "what is playing" is not a thing a
 * setup can hold.
 *
 * A module ring is named by [PREFIX] and its name, so it can sit in a ring, be opened by a hold,
 * and be reached by the same ring stack every other ring uses. Nothing else about it is special:
 * if a module has nothing to show it holds one [app.uncomplace.ui.onehanded.OneHandedItem.Note]
 * slice that says so, because a ring that opens empty is a dead end with no explanation.
 */
enum class OneHandedModule(val id: String, @StringRes val labelRes: Int) {

    /** Cover art, the playing app, and that app's own transport buttons. */
    NOW_PLAYING("now-playing", R.string.one_handed_module_now_playing),

    /** The next few days, each event a slice, and a call joined from the slice that has a link. */
    CALENDAR("calendar", R.string.one_handed_module_calendar),

    /** The app in front: its own info page, its notification settings, and its shortcuts. */
    CURRENT_APP("current-app", R.string.one_handed_module_current_app),
    ;

    companion object {

        /** How a module ring is named wherever a ring id is written: `module:calendar`. */
        const val PREFIX = "module:"

        fun idOf(module: OneHandedModule): String = PREFIX + module.id

        /** The module a ring id names, or null when it names a ring from the setup. */
        fun of(ringId: String): OneHandedModule? {
            if (!ringId.startsWith(PREFIX)) return null
            val id = ringId.removePrefix(PREFIX)
            return entries.firstOrNull { it.id == id }
        }

        /** What a module reads, so the ring never asks the phone for a source it will not draw. */
        fun needsOf(module: OneHandedModule): OneHandedNeeds = when (module) {
            OneHandedModule.NOW_PLAYING -> OneHandedNeeds(nowPlaying = true, position = true)
            OneHandedModule.CALENDAR -> OneHandedNeeds(calendar = true)
            OneHandedModule.CURRENT_APP -> OneHandedNeeds(foreground = true)
        }
    }
}
