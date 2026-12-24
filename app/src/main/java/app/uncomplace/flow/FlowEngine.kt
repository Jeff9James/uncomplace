package app.uncomplace.flow

import kotlin.math.hypot

/** What just happened, in terms the rules are written against. */
data class FlowEvent(
    val kind: String,
    val packageName: String = "",
    val state: String = "",
    val stroke: List<FlowPoint> = emptyList(),
    /** How long the press lasted, for a hold trigger. */
    val heldMillis: Int = 0,
    /** Which way a swipe went: up, down, left or right. */
    val direction: String = "",
) {
    companion object {
        const val DRAWER = "drawer"
        const val HOLD = "hold"
        const val SWIPE = "swipe"
        const val STROKE = "stroke"
        const val APP = "app"
        const val SCREEN = "screen"
        const val BOOT = "boot"
    }
}

/** The facts conditions are judged against, gathered once per event so the engine stays pure. */
data class FlowContext(
    val foregroundPackage: String? = null,
    val vars: Map<String, String> = emptyMap(),
    val minutesOfDay: Int = 0,
)

/**
 * Decides which rules a event starts, and turns them into the exact actions to run.
 *
 * Nothing here holds a Context or an AccessibilityService, which is the point: a rule can be
 * checked without a phone, and the runner that does have a phone only executes what this returns.
 */
class FlowEngine(private val strokeMatcher: StrokeMatcher = StrokeMatcher()) {

    /** Every rule this event starts, in the order they were defined, with vars substituted. */
    fun plan(
        rules: List<FlowRule>,
        event: FlowEvent,
        context: FlowContext,
    ): List<FlowRun> {
        val vars = context.vars.toMutableMap()
        // ${'$'}{foreground} is a fact about the moment, not a rule's own variable, so the engine
        // puts it in scope rather than every rule having to set it.
        context.foregroundPackage?.let { vars["foreground"] = it }
        return rules
            .filter { it.enabled }
            .filter { startsOn(it, event) }
            .mapNotNull { rule ->
                // A rule's own vars are the ones its actions read; the context's are the ones a
                // previous rule in the same chain set, so both are in scope, rule wins.
                val scope = vars + rule.vars
                if (!conditionsHold(rule.conditions, context, scope)) return@mapNotNull null
                vars.putAll(rule.vars)
                FlowRun(rule, rule.actions.map { resolve(it, scope) })
            }
    }

    private fun startsOn(rule: FlowRule, event: FlowEvent): Boolean =
        when (val trigger = rule.trigger) {
            FlowTrigger.Drawer -> event.kind == FlowEvent.DRAWER
            FlowTrigger.Boot -> event.kind == FlowEvent.BOOT
            is FlowTrigger.App -> event.kind == FlowEvent.APP && event.packageName == trigger.packageName
            is FlowTrigger.Screen -> event.kind == FlowEvent.SCREEN && event.state == trigger.state
            is FlowTrigger.Stroke ->
                event.kind == FlowEvent.STROKE && strokeMatcher.matches(trigger.points, event.stroke)
            is FlowTrigger.Hold ->
                event.kind == FlowEvent.HOLD && event.heldMillis >= trigger.millis
            is FlowTrigger.Swipe ->
                event.kind == FlowEvent.SWIPE && event.direction == trigger.direction
        }

    private fun conditionsHold(
        conditions: List<FlowCondition>,
        context: FlowContext,
        vars: Map<String, String>,
    ): Boolean = conditions.all { condition ->
        when (condition) {
            is FlowCondition.App -> {
                val same = context.foregroundPackage == condition.packageName
                if (condition.negate) !same else same
            }
            is FlowCondition.Variable -> {
                val same = vars[condition.name] == condition.value
                if (condition.negate) !same else same
            }
            is FlowCondition.TimeWindow -> inWindow(context.minutesOfDay, condition.from, condition.to)
        }
    }

    /** Replaces ${'$'}{name} with a var and ${'$'}{foreground} with the app in front. */
    fun resolve(action: FlowAction, vars: Map<String, String>): FlowAction = action.copy(
        target = substitute(action.target, vars),
        value = substitute(action.value, vars),
    )

    fun substitute(text: String, vars: Map<String, String>): String {
        if (!text.contains('$')) return text
        val out = StringBuilder(text.length)
        var index = 0
        while (index < text.length) {
            val open = text.indexOf("\${", index)
            if (open < 0) {
                out.append(text, index, text.length)
                break
            }
            out.append(text, index, open)
            val close = text.indexOf('}', open)
            if (close < 0) {
                out.append(text, open, text.length)
                break
            }
            val name = text.substring(open + 2, close)
            out.append(vars[name] ?: "")
            index = close + 1
        }
        return out.toString()
    }

    /** True when [minutes] falls inside a window that may wrap past midnight. */
    fun inWindow(minutes: Int, from: String, to: String): Boolean {
        val start = parseMinutes(from) ?: return true
        val end = parseMinutes(to) ?: return true
        return if (start <= end) {
            minutes in start..end
        } else {
            minutes >= start || minutes <= end
        }
    }

    private fun parseMinutes(text: String): Int? {
        val parts = text.split(':')
        if (parts.size != 2) return null
        val hour = parts[0].toIntOrNull() ?: return null
        val minute = parts[1].toIntOrNull() ?: return null
        if (hour !in 0..23 || minute !in 0..59) return null
        return hour * 60 + minute
    }
}

/**
 * Compares a drawn stroke with a stored one.
 *
 * Both are resampled to the same number of points along their length, so a fast scribble and a
 * slow one compare equal, and both are scaled into their own bounding box, so the same shape
 * drawn in a corner matches the same shape drawn in the middle. The distance that is left is
 * shape alone. This is a $1-style recogniser without the template library: there is exactly one
 * template per rule, and it is the stroke the person drew when they made it.
 */
class StrokeMatcher(private val samples: Int = 24, private val tolerance: Float = 0.22f) {

    fun matches(stored: List<FlowPoint>, drawn: List<FlowPoint>): Boolean {
        if (stored.size < 2 || drawn.size < 2) return false
        return distance(stored, drawn) <= tolerance
    }

    /** Average distance between the two normalised shapes, 0 when identical. */
    fun distance(stored: List<FlowPoint>, drawn: List<FlowPoint>): Float {
        val a = normalise(resample(stored, samples))
        val b = normalise(resample(drawn, samples))
        var total = 0f
        for (index in a.indices) {
            total += hypot(a[index].x - b[index].x, a[index].y - b[index].y)
        }
        return total / a.size
    }

    private fun resample(points: List<FlowPoint>, count: Int): List<FlowPoint> {
        val pathLength = (1 until points.size).sumOf { index ->
            hypot(
                (points[index].x - points[index - 1].x).toDouble(),
                (points[index].y - points[index - 1].y).toDouble(),
            )
        }
        if (pathLength <= 0.0) return List(count) { points.first() }
        val step = pathLength / (count - 1)
        val out = ArrayList<FlowPoint>(count)
        out += points.first()
        var accumulated = 0.0
        var previous = points.first()
        var index = 1
        while (index < points.size) {
            val current = points[index]
            val segment = hypot(
                (current.x - previous.x).toDouble(),
                (current.y - previous.y).toDouble(),
            )
            if (accumulated + segment >= step && segment > 0.0) {
                val ratio = ((step - accumulated) / segment).toFloat()
                val point = FlowPoint(
                    previous.x + (current.x - previous.x) * ratio,
                    previous.y + (current.y - previous.y) * ratio,
                )
                out += point
                previous = point
                accumulated = 0.0
            } else {
                accumulated += segment
                previous = current
                index++
            }
        }
        while (out.size < count) out += points.last()
        return out.take(count)
    }

    private fun normalise(points: List<FlowPoint>): List<FlowPoint> {
        val minX = points.minOf { it.x }
        val maxX = points.maxOf { it.x }
        val minY = points.minOf { it.y }
        val maxY = points.maxOf { it.y }
        val width = (maxX - minX).coerceAtLeast(0.0001f)
        val height = (maxY - minY).coerceAtLeast(0.0001f)
        return points.map { FlowPoint((it.x - minX) / width, (it.y - minY) / height) }
    }
}
