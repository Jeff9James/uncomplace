package app.uncomplace.filter

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity

/**
 * What a home-screen shortcut starts: the veil, or the filter on and off.
 *
 * A shortcut can only launch an activity, so this is the one the launcher's long-press menu and
 * Samsung's Edge panel both point at. It does the work and closes immediately, so nothing of it
 * is ever seen; the shortcut's own label is the whole of its interface.
 */
class FilterShortcutActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        when (intent?.action) {
            ACTION_VEIL -> FilterService.showVeil(this)
            ACTION_TOGGLE -> FilterService.toggle(this)
            ACTION_TIMER -> FilterService.startSleepTimer(this)
        }
        finish()
    }

    companion object {
        const val ACTION_VEIL = "app.uncomplace.filter.SHORTCUT_VEIL"
        const val ACTION_TOGGLE = "app.uncomplace.filter.SHORTCUT_TOGGLE"
        const val ACTION_TIMER = "app.uncomplace.filter.SHORTCUT_TIMER"

        /** The intent a shortcut launches, with the action it should run. */
        fun intent(context: android.content.Context, action: String): Intent =
            Intent(context, FilterShortcutActivity::class.java).setAction(action)
    }
}
