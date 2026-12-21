package app.uncomplace

import android.app.Application
import app.uncomplace.crash.CrashLog

/**
 * The application, which exists for one reason: to be the earliest code the launcher runs.
 *
 * The crash handler is installed before `super.onCreate` and before any other line, so everything
 * this app does afterwards - every store, every screen, every service - is covered by it. Nothing
 * else belongs in here; a line added above the handler would be a line a crash could hide in.
 */
class UncomplaceApp : Application() {

    override fun onCreate() {
        CrashLog.install(this)
        super.onCreate()
    }
}
