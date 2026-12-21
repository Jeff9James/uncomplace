package app.uncomplace.crash

import android.content.Context
import android.os.Build
import app.uncomplace.BuildInfo
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The last crash, written down where the next launch can find it.
 *
 * The launcher has now died twice on his phone before drawing anything, and both times the only
 * evidence was "it closed". A launcher crash takes the process with it, so nothing inside the app
 * can report it after the fact: the report has to be written by the crash itself, from the one
 * handler that runs before the process goes.
 *
 * [install] is the first thing the application does, so a failure in any later init line, in any
 * activity, service or thread, still leaves a file behind. What it cannot catch is a crash before
 * it runs: a failure in attachBaseContext or in a content provider, which happens earlier than
 * any code of ours.
 */
object CrashLog {

    const val FILE_NAME = "crash-last.txt"

    @Volatile
    private var installed = false

    /**
     * Puts the handler in place and chains to whatever was there before, so the process still dies
     * the way the platform expects and the system still shows its own dialog.
     */
    fun install(context: Context) {
        if (installed) return
        installed = true
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { record(app, thread, error) }
            previous?.uncaughtException(thread, error)
        }
    }

    /** The file the report lives in: the app's own external files dir, or internal if there is none. */
    fun file(context: Context): File =
        File(context.getExternalFilesDir(null) ?: context.filesDir, FILE_NAME)

    /** The last crash, or null when the app has not crashed since the last one was cleared. */
    fun read(context: Context): String? = runCatching {
        val report = file(context)
        if (report.exists() && report.length() > 0L) report.readText() else null
    }.getOrNull()

    /** Drops the report, so the next launch goes straight to the launcher. */
    fun clear(context: Context) {
        runCatching { file(context).delete() }
    }

    /**
     * Writes the report. Public because the test drives it directly: calling the installed handler
     * in a test would hand the exception to the platform's own handler and kill the test process.
     */
    fun record(context: Context, thread: Thread, error: Throwable) {
        val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        val report = buildString {
            appendLine("uncomplace crash")
            appendLine("when     " + SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()))
            appendLine("version  " + BuildInfo.VERSION_LABEL)
            appendLine("android  " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")")
            appendLine("model    " + Build.MANUFACTURER + " " + Build.MODEL + " (" + Build.DEVICE + ")")
            appendLine("abis     " + Build.SUPPORTED_ABIS.joinToString(", "))
            appendLine("thread   " + thread.name)
            appendLine()
            append(trace)
        }
        val target = file(context)
        target.parentFile?.mkdirs()
        target.writeText(report)
    }
}
