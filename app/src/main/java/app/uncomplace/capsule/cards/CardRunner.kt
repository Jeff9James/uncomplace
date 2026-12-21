package app.uncomplace.capsule.cards

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * What tapping a card does. It asks the card's kind, so a kind that arrives later runs its own
 * code without anything here changing.
 */
class CardRunner(private val context: Context) {

    fun run(card: CapsuleCard): Boolean =
        CardKinds.find(card.kind)?.run?.invoke(context, card) ?: false

    companion object {

        fun openShortcut(context: Context, card: CapsuleCard): Boolean =
            when (CardTargetType.fromId(card.targetType.ifBlank { null })) {
                CardTargetType.App -> openApp(context, card.target)
                CardTargetType.Web -> openWebsite(context, card.target)
            }

        /**
         * The app's own launcher intent. Not every installed package has one - a service, a
         * keyboard and a system component all have none - so a card pointed at one of those says
         * nothing happened rather than opening something else.
         */
        private fun openApp(context: Context, packageName: String): Boolean {
            if (packageName.isBlank()) return false
            val intent = context.packageManager.getLaunchIntentForPackage(packageName)
                ?: return false
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            intent.addFlags(Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            return runCatching { context.startActivity(intent) }.isSuccess
        }

        /**
         * The dialler, with the number already in it. Not the call itself: that needs the call
         * permission and takes the phone away from the person, and a card should not.
         */
        fun dial(context: Context, number: String): Boolean {
            val uri = ContactNumbers.telUri(number) ?: return false
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse(uri))
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return runCatching { context.startActivity(intent) }.isSuccess
        }

        private fun openWebsite(context: Context, url: String): Boolean {
            val address = CardTargets.normaliseUrl(url) ?: return false
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(address))
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return runCatching { context.startActivity(intent) }.isSuccess
        }
    }
}
