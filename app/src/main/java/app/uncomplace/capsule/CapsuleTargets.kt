package app.uncomplace.capsule

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri

/** Where a target-taking action points: a package name, a phone number, or a link. */
data class CapsuleTarget(val value: String = "", val label: String = "") {
    val isSet: Boolean get() = value.isNotBlank()
}

/**
 * The three targets the actions can point at, kept in their own preferences so the gesture map
 * stays a map of actions and nothing else.
 */
class CapsuleTargets(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun targetFor(action: CapsuleAction): CapsuleTarget = CapsuleTarget(
        value = prefs.getString(keyValue(action), null).orEmpty(),
        label = prefs.getString(keyLabel(action), null).orEmpty(),
    )

    fun setTarget(action: CapsuleAction, target: CapsuleTarget) {
        prefs.edit()
            .putString(keyValue(action), target.value)
            .putString(keyLabel(action), target.label)
            .apply()
    }

    /** Forgets the target, which is how the capsule's own keypad comes back for Call. */
    fun clearTarget(action: CapsuleAction) {
        prefs.edit()
            .remove(keyValue(action))
            .remove(keyLabel(action))
            .apply()
    }

    /** Opens the app the action points at. False when nothing is chosen or it has been removed. */
    fun openApp(context: Context): Boolean {
        val packageName = targetFor(CapsuleAction.OpenApp).value
        if (packageName.isBlank()) return false
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    /**
     * Calls the contact the action points at. With the call permission it dials; without it the
     * dialer opens with the number already in it, which is one tap more and no new prompt.
     */
    fun callContact(context: Context): Boolean {
        val uri = telUri(targetFor(CapsuleAction.Call).value) ?: return false
        val canCall = context.checkSelfPermission(Manifest.permission.CALL_PHONE) ==
            PackageManager.PERMISSION_GRANTED
        val intent = Intent(if (canCall) Intent.ACTION_CALL else Intent.ACTION_DIAL, uri)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    /** Opens the link the action points at, with the scheme filled in when it was left off. */
    fun openWebsite(context: Context): Boolean {
        val url = normaliseUrl(targetFor(CapsuleAction.OpenWebsite).value) ?: return false
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    companion object {

        private const val PREFS = "uncomplace.capsule.targets"

        private val SCHEME = Regex("^[a-zA-Z][a-zA-Z0-9+.\\-]*://")

        private fun keyValue(action: CapsuleAction) = "value.${action.id}"

        private fun keyLabel(action: CapsuleAction) = "label.${action.id}"

        /**
         * A link as a browser needs it: trimmed, given a scheme when the person left it off, and
         * null when there is nothing a browser could open. Pure, so it is tested on the JVM.
         */
        fun normaliseUrl(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) return null
            val withScheme = if (SCHEME.containsMatchIn(trimmed)) trimmed else "https://$trimmed"
            val host = withScheme
                .substringAfter("://", "")
                .substringBefore('/')
                .substringBefore('?')
                .substringBefore('#')
            if (host.isEmpty() || !host.contains('.')) return null
            return withScheme
        }

        /**
         * A number as the dialer needs it: digits and one leading plus, and null when what is left
         * could not be a number. Pure, so it is tested on the JVM.
         */
        fun cleanNumber(raw: String): String? {
            val digits = raw.filter { it.isDigit() || it == '+' }
            return if (digits.count { it.isDigit() } < 3) null else digits
        }

        fun telUri(raw: String): Uri? {
            val number = cleanNumber(raw) ?: return null
            return Uri.parse("tel:$number")
        }
    }
}
