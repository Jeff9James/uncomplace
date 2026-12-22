package app.uncomplace.ui.onehanded

import android.content.Context
import app.uncomplace.R
import app.uncomplace.data.InstalledApp
import app.uncomplace.data.OneHandedAction
import app.uncomplace.data.OneHandedNeeds
import app.uncomplace.data.OneHandedSetup
import app.uncomplace.data.OneHandedSlider
import app.uncomplace.onehanded.OneHandedLive
import app.uncomplace.onehanded.OneHandedLiveState
import app.uncomplace.onehanded.OneHandedModule
import app.uncomplace.onehanded.OneHandedResult
import app.uncomplace.onehanded.OneHandedRuntime

/**
 * What the three module rings hold, and what their slices do.
 *
 * A module ring is not written down in the setup: it is resolved from the phone each time it
 * opens, so the same ring is the track that is playing now and the three buttons that belong to
 * it. Everything here goes through something that already exists — [OneHandedRuntime] for the
 * actions, [OneHandedLive] for the reads — so a module is a view of the ring, never a second
 * implementation of it.
 *
 * An empty module is a Note rather than an empty ring. A ring that opens with nothing in it is a
 * dead end that cannot say why, and "nothing is playing" is a true sentence.
 */
object OneHandedModuleItems {

    fun of(
        context: Context,
        module: OneHandedModule,
        live: OneHandedLiveState,
    ): List<OneHandedItem> = when (module) {
        OneHandedModule.NOW_PLAYING -> nowPlaying(context, live)
        OneHandedModule.CALENDAR -> calendar(context, live)
        OneHandedModule.CURRENT_APP -> currentApp(context, live)
    }

    /**
     * The transport, in the order a thumb reads it: back, play or pause, forward, and the track's
     * own position as a slider so the module can scrub as well as skip.
     */
    private fun nowPlaying(context: Context, live: OneHandedLiveState): List<OneHandedItem> {
        if (live.nowPlaying == null) {
            return listOf(OneHandedItem.Note(context.getString(R.string.one_handed_nothing_playing)))
        }
        return listOf(
            OneHandedItem.Action(
                OneHandedAction.PREVIOUS_TRACK,
                context.getString(R.string.onehanded_action_previous_track),
            ),
            OneHandedItem.Action(
                OneHandedAction.PLAY_PAUSE,
                context.getString(R.string.onehanded_action_play_pause),
            ),
            OneHandedItem.Action(
                OneHandedAction.NEXT_TRACK,
                context.getString(R.string.onehanded_action_next_track),
            ),
            OneHandedItem.Slider(
                OneHandedSlider.SONG_POSITION,
                context.getString(R.string.onehanded_slider_song_position),
            ),
        )
    }

    /** The next few days, one slice each. A slice with a call link joins it on a hold. */
    private fun calendar(context: Context, live: OneHandedLiveState): List<OneHandedItem> {
        if (live.events.isEmpty()) {
            return listOf(OneHandedItem.Note(context.getString(R.string.one_handed_nothing_scheduled)))
        }
        return live.events.map { event ->
            val time = OneHandedLive.eventTimeText(context, event.startMillis)
            OneHandedItem.Event(
                event = event,
                label = listOf(time, event.title).filter { it.isNotBlank() }.joinToString(" "),
            )
        }
    }

    /**
     * The app in front: its info page, its notification settings, and its own shortcuts. Force
     * stop is not here by the person's own decision, and split screen is the actions batch's row,
     * so neither is invented here.
     */
    private fun currentApp(context: Context, live: OneHandedLiveState): List<OneHandedItem> {
        val app = live.foreground
            ?: return listOf(OneHandedItem.Note(context.getString(R.string.one_handed_no_current_app)))
        return listOf(
            OneHandedItem.AppInfo(app.packageName, context.getString(R.string.one_handed_app_info)),
            OneHandedItem.AppNotifications(
                app.packageName,
                context.getString(R.string.one_handed_app_notifications),
            ),
            OneHandedItem.Ring(
                OneHandedLive.shortcutRingId(app.packageName),
                context.getString(R.string.one_handed_app_shortcuts),
            ),
        )
    }

    /**
     * The module a slice opens, for the slices that are doors rather than buttons. Null for
     * everything else, which is what tells the ring to run the slice instead of descending.
     */
    fun ringFor(item: OneHandedItem): String? = when (item) {
        is OneHandedItem.NowPlaying -> OneHandedModule.idOf(OneHandedModule.NOW_PLAYING)
        is OneHandedItem.Calendar -> OneHandedModule.idOf(OneHandedModule.CALENDAR)
        is OneHandedItem.CurrentApp -> OneHandedModule.idOf(OneHandedModule.CURRENT_APP)
        else -> null
    }

    /**
     * Running a module's own slice. Null when the slice is not one of these, so the caller keeps
     * its own handling and nothing is run twice.
     */
    fun run(context: Context, item: OneHandedItem, held: Boolean): OneHandedResult? = when (item) {
        is OneHandedItem.Event -> {
            if (held && item.event.joinUrl.isNotBlank()) {
                if (OneHandedLive.openUrl(context, item.event.joinUrl)) {
                    OneHandedResult.Done
                } else {
                    OneHandedResult.Unavailable(R.string.one_handed_join_missing)
                }
            } else if (OneHandedLive.openEvent(context, item.event.eventId)) {
                OneHandedResult.Done
            } else {
                OneHandedResult.Unavailable(R.string.pie_action_missing)
            }
        }

        is OneHandedItem.AppInfo -> OneHandedRuntime.openAppInfoPage(context, item.packageName)
        is OneHandedItem.AppNotifications ->
            OneHandedRuntime.openAppNotifications(context, item.packageName)

        else -> null
    }
}

/**
 * Every slice of a ring, whichever kind of ring it is: one from the setup, one of the app's own
 * shortcuts, or a module read from the phone. The inner ring and the outer ring both resolve
 * through here, so a setup can put anything a ring holds on either band.
 */
internal fun ringItems(
    context: Context,
    setup: OneHandedSetup,
    ringId: String,
    apps: List<InstalledApp>,
    recent: List<String>,
    live: OneHandedLiveState,
): List<OneHandedItem> {
    if (ringId.isBlank()) return emptyList()

    OneHandedModule.of(ringId)?.let { module ->
        return OneHandedModuleItems.of(context, module, live)
    }

    OneHandedLive.packageOfShortcutRing(ringId)?.let { packageName ->
        val shortcuts = live.shortcuts
        return if (shortcuts.isEmpty()) {
            // An app with nothing to publish still gets a ring, with the app in it: an empty ring
            // is a dead end that says nothing, and the app is the one true thing here.
            listOf(OneHandedItem.OpenApp(packageName, live.foreground?.label ?: packageName))
        } else {
            shortcuts.map { OneHandedItem.Shortcut(it) }
        }
    }

    val ring = setup.ring(ringId) ?: return emptyList()
    return resolve(context, setup, ring, apps, recent, live.recentPackages)
}

/** What a ring id needs read, whether it names a module or a ring from the setup. */
internal fun needsOf(setup: OneHandedSetup, ringId: String): OneHandedNeeds {
    if (ringId.isBlank()) return OneHandedNeeds()
    OneHandedModule.of(ringId)?.let { return OneHandedModule.needsOf(it) }
    return setup.ring(ringId)?.let { OneHandedNeeds.of(it) } ?: OneHandedNeeds()
}

/** Two rings' needs together, so one read serves both bands. */
internal infix fun OneHandedNeeds.or(other: OneHandedNeeds): OneHandedNeeds = OneHandedNeeds(
    nowPlaying = nowPlaying || other.nowPlaying,
    calendar = calendar || other.calendar,
    foreground = foreground || other.foreground,
    position = position || other.position,
    recent = recent || other.recent,
)
