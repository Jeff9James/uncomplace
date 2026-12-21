package app.uncomplace.data

/**
 * What a hold runs, wherever a hold can be set: on a slice, on a group, or on the ring's own
 * centre.
 *
 * The hold used to be a bare [OneHandedAction] id, and a bare id is still read as one, so every setup
 * written before this file keeps working. The four targets are what Sensu sells as a second
 * action: run something, open an app, open another ring, or show the app's own info page.
 *
 * Force stop is deliberately absent. It needs either `KILL_BACKGROUND_PROCESSES`, which cannot
 * stop a foreground app and which this app does not hold, or a click-by-text step in the flow
 * runner, which does not exist yet. A target that cannot work is worse than a target that is not
 * offered.
 */
sealed interface OneHandedHold {

    /** Run one of the ring's own actions. */
    data class Action(val action: OneHandedAction) : OneHandedHold

    /** Open an app by its flattened component. */
    data class App(val component: String) : OneHandedHold

    /** Open another ring, which is how a group's hold opens a ring of its choosing. */
    data class Ring(val ringId: String) : OneHandedHold

    /** The app's own settings page: the app info Android already has, with no permission. */
    data object AppInfo : OneHandedHold
}

object OneHandedHolds {

    /** The one target with no argument. */
    const val APP_INFO = "appinfo"

    private const val ACTION = "action:"
    private const val APP = "app:"
    private const val RING = "ring:"

    /** Reads what was written down, or null when it names nothing this app can run. */
    fun parse(raw: String): OneHandedHold? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        return when {
            text == APP_INFO -> OneHandedHold.AppInfo
            text.startsWith(ACTION) ->
                OneHandedAction.of(text.removePrefix(ACTION))?.let { OneHandedHold.Action(it) }
            text.startsWith(APP) ->
                text.removePrefix(APP).trim().ifEmpty { null }?.let { OneHandedHold.App(it) }
            text.startsWith(RING) ->
                text.removePrefix(RING).trim().ifEmpty { null }?.let { OneHandedHold.Ring(it) }
            // A bare id is how a hold was written before there were targets.
            else -> OneHandedAction.of(text)?.let { OneHandedHold.Action(it) }
        }
    }

    fun format(hold: OneHandedHold): String = when (hold) {
        is OneHandedHold.Action -> ACTION + hold.action.id
        is OneHandedHold.App -> APP + hold.component
        is OneHandedHold.Ring -> RING + hold.ringId
        OneHandedHold.AppInfo -> APP_INFO
    }

    /**
     * What the picker offers for one slice: every action, app info when the slice is an app (it is
     * that app's page), and every ring there is.
     */
    fun offersFor(slice: OneHandedSlice, rings: List<OneHandedRing>): List<OneHandedHold> {
        val offers = ArrayList<OneHandedHold>(OneHandedAction.entries.size + rings.size + 1)
        OneHandedAction.entries.forEach { offers += OneHandedHold.Action(it) }
        if (slice.kind == OneHandedSliceKind.APP) offers += OneHandedHold.AppInfo
        rings.forEach { offers += OneHandedHold.Ring(it.id) }
        return offers
    }

    /** What the picker offers for a ring's centre: actions and other rings, never app info. */
    fun offersForRing(rings: List<OneHandedRing>): List<OneHandedHold> {
        val offers = ArrayList<OneHandedHold>(OneHandedAction.entries.size + rings.size)
        OneHandedAction.entries.forEach { offers += OneHandedHold.Action(it) }
        rings.forEach { offers += OneHandedHold.Ring(it.id) }
        return offers
    }
}
