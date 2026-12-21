import app.uncomplace.data.Control
import app.uncomplace.data.ControlRule
import app.uncomplace.data.Controls
import org.json.JSONObject
import java.io.File

fun main() {
    val dir = File("app/src/main/assets/themes")
    val ids = listOf("liquid-glass", "hacker-terminal", "pixelated")
    val loaded = LinkedHashMap<String, Pair<Controls, JSONObject>>()

    for (id in ids) {
        val root = JSONObject(File(dir, "$id.json").readText())
        val block = root.optJSONObject("controls")
            ?: error("$id has no controls block")
        val controls = Controls.fromJson(block)
        loaded[id] = controls to block
        val gaps = controls.gaps()
        println("$id: declares ${controls.rules.size}/${Control.entries.size}, gaps=${gaps.size} ${gaps.map { it.id }}")
    }

    // Raw legality: no value outside the closed sets, nothing silently coerced.
    var illegal = 0
    for ((id, pair) in loaded) {
        val block = pair.second
        for (key in block.keys()) {
            if (key != "default" && key != "modal" && key !in Control.BY_ID) { println("  $id: unknown control '$key'"); illegal++ }
            val rule = block.optJSONObject(key) ?: continue
            val checks = listOf(
                "surface" to ControlRule.SURFACES,
                "edge" to ControlRule.EDGES,
                "light" to ControlRule.LIGHTS,
                "shadow" to ControlRule.SHADOWS,
                "tint" to ControlRule.TINTS,
                "shape" to ControlRule.SHAPES,
            )
            for ((field, allowed) in checks) {
                if (rule.has(field)) {
                    val v = rule.optString(field)
                    if (v !in allowed) { println("  $id/$key.$field='$v' not in $allowed"); illegal++ }
                }
            }
        }
    }
    println("illegal values: $illegal")

    // Distinctness: how many of the 19 controls each pair describes differently.
    for (i in ids.indices) for (j in i + 1 until ids.size) {
        val a = loaded[ids[i]]!!.first
        val b = loaded[ids[j]]!!.first
        val diff = Control.entries.count { a.of(it) != b.of(it) }
        val sameSurface = Control.entries.count { a.of(it).surface == b.of(it).surface }
        println("${ids[i]} vs ${ids[j]}: $diff/${Control.entries.size} controls differ, $sameSurface/${Control.entries.size} share a surface")
    }

    // Round trip.
    for ((id, pair) in loaded) {
        val again = Controls.fromJson(pair.first.toJson())
        println("$id round-trip: ${again == pair.first}")
    }

    // The modal rule: what each theme does to the page behind a dialog.
    for ((id, pair) in loaded) {
        val m = pair.first.modal
        println("$id modal: scrim=${m.scrim} amount=${m.amount} note=${m.note.take(40)}...")
    }
    val scrims = loaded.values.map { it.first.modal.scrim }.toSet()
    println("distinct scrims: ${scrims.size}/${loaded.size} $scrims")

    // Ramps.
    for (id in ids) {
        val root = JSONObject(File(dir, "$id.json").readText())
        val type = root.optJSONObject("type")
        val ramp = type?.optJSONObject("ramp")
        val family = type?.optString("family")
        val sizes = ramp?.keys()?.asSequence()?.map { it to ramp.optDouble(it) }?.toList() ?: emptyList()
        println("$id family=$family ramp=${sizes.size} roles ${sizes.minByOrNull { it.second }?.let { "${it.first}@${it.second}" }} .. ${sizes.maxByOrNull { it.second }?.let { "${it.first}@${it.second}" }}")
    }

    // The surfaces each theme uses, for the report.
    for ((id, pair) in loaded) {
        val bySurface = Control.entries.groupBy { pair.first.of(it).surface }.mapValues { it.value.size }
        println("$id surfaces: $bySurface")
    }
}
