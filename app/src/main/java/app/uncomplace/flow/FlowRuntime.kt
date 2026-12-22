package app.uncomplace.flow

import android.accessibilityservice.AccessibilityService
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.time.LocalTime
import java.util.concurrent.Executors

/**
 * The one place an event becomes work.
 *
 * Both services call in here (the accessibility service for app and screen changes, the overlay
 * for the handle), and the rule store is read at the moment of the event rather than cached, so a
 * rule edited a second ago is already live. Everything runs on one background thread, in order,
 * because two rules that both press Back should not interleave.
 */
object FlowRuntime {

    private val engine = FlowEngine()
    private val worker = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "flow-runner").apply { isDaemon = true }
    }

    @Volatile
    private var accessibilityService: AccessibilityService? = null

    /** The app in front, as last reported by the accessibility service. */
    @Volatile
    var foregroundPackage: String? = null
        private set

    /** The last run, for a drawer that wants to say what happened. */
    var lastRun by mutableStateOf<FlowRunReport?>(null)
        private set

    fun attach(service: AccessibilityService) {
        accessibilityService = service
    }

    fun detach(service: AccessibilityService) {
        if (accessibilityService === service) accessibilityService = null
    }

    fun accessibility(): AccessibilityService? = accessibilityService

    fun hasAccessibility(): Boolean = accessibilityService != null

    fun runner(context: Context): FlowRunner {
        val app = context.applicationContext
        val store = FlowStore(app)
        return FlowRunner(
            context = app,
            rules = { FlowStore(app).rules },
            accessibility = { accessibilityService },
            clipboard = ClipboardHistory(app),
        )
    }

    /** Turns an event into runs and executes them, off the main thread. */
    fun dispatch(context: Context, event: FlowEvent) {
        val app = context.applicationContext
        worker.execute {
            val store = FlowStore(app)
            if (!store.enabled) return@execute
            val runs = engine.plan(
                rules = store.rules,
                event = event,
                context = FlowContext(
                    foregroundPackage = foregroundPackage,
                    minutesOfDay = LocalTime.now().let { it.hour * 60 + it.minute },
                ),
            )
            if (runs.isEmpty()) return@execute
            executeRuns(app, runs)
        }
    }

    /** Runs one rule by hand, from the drawer or the rule list. */
    fun runNow(context: Context, rule: FlowRule) {
        val app = context.applicationContext
        worker.execute { executeRuns(app, listOf(FlowRun(rule, rule.actions))) }
    }

    /**
     * Whoever wants the app in front as it changes. The privacy veil reads it here rather than
     * asking the usage service every second and a half: a window change is the event, and this is
     * the one place that already receives it.
     */
    private val foregroundListeners =
        java.util.concurrent.CopyOnWriteArrayList<(String?) -> Unit>()

    fun addForegroundListener(listener: (String?) -> Unit) {
        foregroundListeners += listener
    }

    fun removeForegroundListener(listener: (String?) -> Unit) {
        foregroundListeners -= listener
    }

    fun setForeground(packageName: String?) {
        foregroundPackage = packageName
        foregroundListeners.forEach { listener -> runCatching { listener(packageName) } }
    }

    private fun executeRuns(app: Context, runs: List<FlowRun>) {
        val runner = runner(app)
        val vars = mutableMapOf<String, String>()
        val steps = ArrayList<FlowStepResult>()
        for (run in runs) {
            steps += runner.execute(run, vars = vars)
        }
        lastRun = FlowRunReport(
            ruleName = runs.firstOrNull()?.rule?.name.orEmpty(),
            ruleCount = runs.size,
            steps = steps,
        )
    }
}

/** What a run did, step by step, so the drawer can show a failure instead of a silent nothing. */
data class FlowRunReport(
    val ruleName: String,
    val ruleCount: Int,
    val steps: List<FlowStepResult>,
) {
    val failures: List<FlowStepResult> get() = steps.filter { !it.ok }
}
