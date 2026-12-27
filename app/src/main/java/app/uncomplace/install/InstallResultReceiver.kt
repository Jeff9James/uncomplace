package app.uncomplace.install

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.widget.Toast

/**
 * What Android said about an install.
 *
 * The system installer reports through the pending intent the session was committed with, so this
 * is where the answer lands: installed, or refused and why. The app shows it rather than swallowing
 * it, because "nothing happened" is the one outcome a person cannot act on.
 */
class InstallResultReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION = "app.uncomplace.install.RESULT"
        const val EXTRA_SESSION = "session"

        /** The last thing Android said, for the surface to read after the sheet closes. */
        @Volatile
        var lastStatus: String? = null
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val status = intent.getIntExtra(
            PackageInstaller.EXTRA_STATUS,
            PackageInstaller.STATUS_FAILURE,
        )
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        lastStatus = when (status) {
            PackageInstaller.STATUS_SUCCESS -> "Installed."
            PackageInstaller.STATUS_PENDING_USER_ACTION -> "Waiting for you to confirm the install."
            PackageInstaller.STATUS_FAILURE_ABORTED -> "The install was cancelled."
            PackageInstaller.STATUS_FAILURE_BLOCKED -> "Android blocked the install. " +
                (message ?: "It may be a package this phone does not allow.")
            PackageInstaller.STATUS_FAILURE_CONFLICT -> "That app is already installed with a " +
                "different signature, so Android refused the update."
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "That app is not compatible with " +
                "this phone."
            PackageInstaller.STATUS_FAILURE_INVALID -> "That file is not a valid APK."
            PackageInstaller.STATUS_FAILURE_STORAGE -> "There is not enough space to install it."
            else -> "The install did not finish: " + (message ?: "Android gave no reason.")
        }
        Toast.makeText(context, lastStatus, Toast.LENGTH_LONG).show()
    }
}
