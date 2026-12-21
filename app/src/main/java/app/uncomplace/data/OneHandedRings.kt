package app.uncomplace.data

/**
 * Which ring is open, as a stack, so a ring inside a ring has somewhere to come back to.
 *
 * The stack always holds at least one entry: the ring the handle opened. Descending pushes the
 * ring that was chosen, and the back tap drops the last one, which lands on the parent instead of
 * closing everything.
 */
object OneHandedRings {

    fun open(primaryRingId: String): List<String> = listOf(primaryRingId)

    fun current(stack: List<String>, fallback: String): String = stack.lastOrNull() ?: fallback

    /** Pushes [ringId], unless it is already the open ring: a ring that holds itself is no move. */
    fun descend(stack: List<String>, ringId: String): List<String> =
        if (ringId.isBlank() || stack.lastOrNull() == ringId) stack else stack + ringId

    /** One level up. At the ring the handle opened there is nowhere to go, so this is a no-op. */
    fun back(stack: List<String>): List<String> = if (stack.size > 1) stack.dropLast(1) else stack

    fun canGoBack(stack: List<String>): Boolean = stack.size > 1
}
