package app.uncomplace

import app.uncomplace.json.JsonDocs
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What one document costs to read.
 *
 * The whole-app-as-a-document design puts a parser between a pasted text and the launcher's own
 * screens, so the parser's cost is the one number that decides whether the design is honest on a
 * 720 by 1600 phone with 4 GB of RAM. This test measures it instead of arguing about it: it builds
 * a document the size of the launcher (six screens, every one of them at the per-screen node cap)
 * and times validate, which is parse plus the model build the renderer consumes.
 *
 * The numbers print. They are not assertions about a budget, because a JVM on a shared CI runner is
 * not his phone and a test that fails on a slow runner teaches nothing; the assertion here is only
 * that the document is valid, so the timing is a measurement of work that really happens rather
 * than of an error path.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class JsonResolveCostTest {

    /** One screen at the per-screen cap: a column of rows, each row a label and a reading. */
    private fun screen(index: Int, rows: Int): JSONObject {
        val children = JSONArray()
        for (row in 0 until rows) {
            val cells = JSONArray()
            cells.put(
                JSONObject()
                    .put("type", "text")
                    .put("text", "ROW " + (row + 1) + " // LABEL")
                    .put("size", 11),
            )
            cells.put(
                JSONObject()
                    .put("type", "text")
                    .put("text", "{battery.level}% · {storage.usedPercent}% · {apps.count}")
                    .put("size", 11)
                    .put("color", "muted"),
            )
            children.put(JSONObject().put("type", "row").put("gap", 6).put("children", cells))
        }
        return JSONObject()
            .put("id", "screen" + index)
            .put("title", "SCREEN " + (index + 1))
            .put("content", JSONObject().put("type", "column").put("gap", 6).put("children", children))
    }

    /** A whole launcher: six screens, each at the 120 node cap. */
    private fun launcher(rows: Int): String {
        val screens = JSONArray()
        for (index in 0 until 6) screens.put(screen(index, rows))
        return JSONObject()
            .put("schemaVersion", 1)
            .put("kind", "app")
            .put("id", "launcher")
            .put("name", "Launcher")
            .put("start", "screen0")
            .put("screens", screens)
            .toString()
    }

    /** A widget: one screen's worth of nodes, the size every home-screen widget is held to. */
    private fun widget(rows: Int): String {
        val children = JSONArray()
        for (row in 0 until rows) {
            children.put(
                JSONObject()
                    .put("type", "row")
                    .put("gap", 4)
                    .put(
                        "children",
                        JSONArray()
                            .put(JSONObject().put("type", "text").put("text", "K" + row).put("size", 10))
                            .put(
                                JSONObject()
                                    .put("type", "text")
                                    .put("text", "{clock.time}")
                                    .put("size", 10),
                            ),
                    ),
            )
        }
        return JSONObject()
            .put("schemaVersion", 1)
            .put("kind", "widget")
            .put("id", "bench")
            .put("name", "Bench")
            .put("content", JSONObject().put("type", "column").put("gap", 4).put("children", children))
            .toString()
    }

    private fun time(label: String, iterations: Int = 60, body: () -> Unit) {
        // Warm up first: the first pass through the parser loads classes and builds the regexes,
        // and a cold first call is not what a second paste costs.
        repeat(5) { body() }
        val samples = ArrayList<Double>(iterations)
        for (i in 0 until iterations) {
            val start = System.nanoTime()
            body()
            samples.add((System.nanoTime() - start) / 1_000_000.0)
        }
        samples.sort()
        val mean = samples.average()
        val p95 = samples[(samples.size * 95) / 100 - 1]
        println(
            "RESOLVE COST " + label +
                " mean=" + String.format("%.3f", mean) + "ms" +
                " p95=" + String.format("%.3f", p95) + "ms" +
                " min=" + String.format("%.3f", samples.first()) + "ms" +
                " max=" + String.format("%.3f", samples.last()) + "ms" +
                " n=" + iterations +
                " jvm=" + System.getProperty("java.version") +
                " cores=" + Runtime.getRuntime().availableProcessors(),
        )
    }

    @Test
    fun aWholeLauncherCostsWhatItCosts() {
        val launcher = launcher(rows = 26)
        val first = JsonDocs.validate(launcher)
        if (first.errors.isNotEmpty()) {
            println("RESOLVE COST benchmark document is not valid: " +
                first.errors.joinToString("; ") { it.render() })
        }
        assertTrue(
            "the benchmark document has to be valid, or the timing measures an error path",
            first.errors.isEmpty(),
        )
        val nodes = 6 * (1 + 26 * 3)
        println("RESOLVE COST document nodes~" + nodes + " bytes=" + launcher.length)

        time("launcher-6-screens") { JsonDocs.validate(launcher) }

        val widget = widget(rows = 29)
        val widgetResult = JsonDocs.validate(widget)
        if (widgetResult.errors.isNotEmpty()) {
            println("RESOLVE COST widget is not valid: " +
                widgetResult.errors.joinToString("; ") { it.render() })
        }
        assertTrue(widgetResult.errors.isEmpty())
        time("widget-1-screen", iterations = 200) { JsonDocs.validate(widget) }
    }
}
