package app.uncomplace

import android.app.Application
import app.uncomplace.crash.CrashLog
import app.uncomplace.mini.MiniEventRuntime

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
        // The mini events read the system's own broadcasts, so they have to be listening from the
        // first moment the app runs, not from the moment the capsule is switched on. The start is
        // idempotent, so the capsule calling it too costs nothing.
        MiniEventRuntime.start(this)
        // The icons he replaced are indexed from disk before the first home screen is drawn: an
        // icon that arrives a frame late is a tile that flashes the app's own icon and then his.
        app.uncomplace.data.IconOverrides.install(this)
    }
}
