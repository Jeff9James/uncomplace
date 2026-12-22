package app.uncomplace.flow

/**
 * One swipe of a scroll action: where the finger starts and ends down the screen, when it starts,
 * and how long it takes. Fractions of the screen's height, so the same plan works on any phone.
 *
 * It is data rather than a gesture so it can be checked without a device: a gesture needs the
 * framework, a list of numbers does not, and the numbers are the part that can be wrong.
 */
internal data class ScrollStroke(
    val from: Float,
    val to: Float,
    val startMs: Long,
    val durationMs: Long,
) {
    val endMs: Long get() = startMs + durationMs
}

/**
 * What each scroll direction actually swipes.
 *
 * A service declared without `canRetrieveWindowContent` cannot read the screen, so it cannot see
 * where a list ends, which slice of a list is showing, or whether the app under it scrolls at all.
 * Every one of these is therefore a fixed swipe or a fixed run of swipes: "scroll down" is one
 * flick, "page down" is a longer one, and "scroll to the bottom" is a run of flicks that reaches
 * the end of an ordinary list and then does nothing, which is the honest version of an action that
 * cannot know when to stop.
 */
internal object ScrollPlan {

    /** Every direction a caller may name, in the order the ring offers them. */
    val directions: List<String> = listOf(
        "forward",
        "backward",
        "pageForward",
        "pageBackward",
        "top",
        "bottom",
    )

    /** The swipes for one direction, or null when the name is not one of [directions]. */
    fun of(direction: String): List<ScrollStroke>? = when (direction) {
        "forward" -> listOf(ScrollStroke(0.70f, 0.30f, 0L, 240L))
        "backward" -> listOf(ScrollStroke(0.30f, 0.70f, 0L, 240L))
        "pageForward" -> listOf(ScrollStroke(0.85f, 0.15f, 0L, PAGE_MS))
        "pageBackward" -> listOf(ScrollStroke(0.15f, 0.85f, 0L, PAGE_MS))
        "bottom" -> run(forward = true)
        "top" -> run(forward = false)
        else -> null
    }

    /**
     * A run of flicks, one after another, in a single gesture so the caller is not held while they
     * play out. The platform allows ten strokes in one gesture and a minute of total duration;
     * [FLICKS] flicks of [FLICK_MS] with a short gap between them stay well inside both.
     */
    private fun run(forward: Boolean): List<ScrollStroke> = (0 until FLICKS).map { index ->
        val start = index * (FLICK_MS + FLICK_GAP_MS)
        if (forward) {
            ScrollStroke(0.85f, 0.20f, start, FLICK_MS)
        } else {
            ScrollStroke(0.20f, 0.85f, start, FLICK_MS)
        }
    }

    /** How many flicks a "to the top" or "to the bottom" is. */
    const val FLICKS = 6

    /** A page is slower than a flick: it should move about a screen, not fling past it. */
    private const val PAGE_MS = 300L

    /** A flick is short and fast, so the list keeps moving after the finger lifts. */
    private const val FLICK_MS = 160L

    /** Long enough for the last flick to settle before the next one starts. */
    private const val FLICK_GAP_MS = 60L
}
