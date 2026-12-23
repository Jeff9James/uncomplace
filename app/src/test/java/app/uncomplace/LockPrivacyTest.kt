package app.uncomplace

import android.app.KeyguardManager
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.UserHandle
import android.provider.Settings
import android.service.notification.StatusBarNotification
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.lock.contentWithheld
import app.uncomplace.lock.toLockNotification
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The lock panel may not show what the phone says is private.
 *
 * Every case here is a notification this test makes for itself: its own title, its own text, its
 * own sender, marked secret or private, on a keyguard this test locks and unlocks. Nothing here
 * reads a real notification, and nothing here is one of the user's messages.
 *
 * The mapper is the one the panel runs, so these assertions are about the rows the lock screen
 * would draw, not about a copy of the rule.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LockPrivacyTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun lock(locked: Boolean) {
        val keyguard = context.getSystemService(KeyguardManager::class.java)
        shadowOf(keyguard).setKeyguardLocked(locked)
    }

    /** The phone's own switch for private notifications on the lock screen. */
    private fun allowPrivate(value: Int?) {
        if (value == null) {
            Settings.Secure.putString(
                context.contentResolver,
                "lock_screen_allow_private_notifications",
                null,
            )
        } else {
            Settings.Secure.putInt(
                context.contentResolver,
                "lock_screen_allow_private_notifications",
                value,
            )
        }
    }

    private fun notification(
        visibility: Int,
        withReply: Boolean = true,
    ): Notification {
        val builder = Notification.Builder(context, "test")
            .setContentTitle("SYNTHETIC TITLE")
            .setContentText("SYNTHETIC BODY")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setVisibility(visibility)
            .setContentIntent(
                PendingIntent.getActivity(
                    context,
                    0,
                    Intent(Intent.ACTION_VIEW),
                    PendingIntent.FLAG_IMMUTABLE,
                ),
            )
        if (withReply) {
            val reply = android.app.RemoteInput.Builder("reply").setLabel("Reply").build()
            builder.addAction(
                Notification.Action.Builder(
                    android.graphics.drawable.Icon.createWithResource(
                        context,
                        android.R.drawable.ic_dialog_email,
                    ),
                    "Reply",
                    PendingIntent.getActivity(
                        context,
                        1,
                        Intent(Intent.ACTION_VIEW),
                        PendingIntent.FLAG_IMMUTABLE,
                    ),
                ).addRemoteInput(reply).build(),
            )
        }
        return builder.build()
    }

    private fun mapped(notification: Notification) = StatusBarNotification(
        "com.example.synthetic",
        "com.example.synthetic",
        1,
        null,
        1000,
        1000,
        notification,
        UserHandle.of(0),
        System.currentTimeMillis(),
    ).toLockNotification(context)

    private fun assertNothingVisible(entry: app.uncomplace.lock.LockNotification) {
        assertTrue("the row is withheld", entry.withheld)
        assertNull("no title", entry.title)
        assertNull("no body", entry.text)
        assertNull("no sender", entry.person)
        assertFalse("no picture", entry.hasPicture)
        assertFalse("cannot open", entry.canOpen)
        assertFalse("cannot reply", entry.canReply)
    }

    @Test
    fun `a secret notification on a locked phone shows nothing`() {
        lock(true)
        allowPrivate(1)
        val entry = mapped(notification(Notification.VISIBILITY_SECRET))
        assertNotNull("a row still exists", entry)
        assertNothingVisible(entry!!)
        assertTrue("it can still be dismissed", entry.canDismiss)
    }

    @Test
    fun `a private notification on a locked phone with private content off shows nothing`() {
        lock(true)
        allowPrivate(0)
        assertNothingVisible(mapped(notification(Notification.VISIBILITY_PRIVATE))!!)
    }

    @Test
    fun `a private notification on a locked phone with private content on shows its content`() {
        lock(true)
        allowPrivate(1)
        val entry = mapped(notification(Notification.VISIBILITY_PRIVATE))!!
        assertFalse(entry.withheld)
        assertEquals("SYNTHETIC TITLE", entry.title)
        assertEquals("SYNTHETIC BODY", entry.text)
        assertTrue(entry.canOpen)
        assertTrue(entry.canReply)
    }

    @Test
    fun `a public notification on a locked phone shows its content`() {
        lock(true)
        allowPrivate(0)
        val entry = mapped(notification(Notification.VISIBILITY_PUBLIC))!!
        assertFalse(entry.withheld)
        assertEquals("SYNTHETIC TITLE", entry.title)
        assertTrue(entry.canReply)
    }

    @Test
    fun `an unmarked notification on a locked phone follows the phone setting`() {
        lock(true)
        allowPrivate(0)
        // The builder's default is private, which is what an app that says nothing means.
        assertNothingVisible(mapped(notification(Notification.VISIBILITY_PRIVATE))!!)
        allowPrivate(1)
        assertFalse(mapped(notification(Notification.VISIBILITY_PRIVATE))!!.withheld)
    }

    @Test
    fun `a setting that cannot be read withholds the content`() {
        lock(true)
        allowPrivate(null)
        assertTrue(contentWithheld(context, notification(Notification.VISIBILITY_PRIVATE)))
        assertNothingVisible(mapped(notification(Notification.VISIBILITY_PRIVATE))!!)
    }

    @Test
    fun `an unlocked phone shows a secret notification`() {
        lock(false)
        allowPrivate(0)
        val entry = mapped(notification(Notification.VISIBILITY_SECRET))!!
        assertFalse(entry.withheld)
        assertEquals("SYNTHETIC TITLE", entry.title)
        assertTrue(entry.canReply)
    }

    @Test
    fun `a withheld notification with no text at all is still a row`() {
        lock(true)
        allowPrivate(0)
        val bare = Notification.Builder(context, "test")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setVisibility(Notification.VISIBILITY_SECRET)
            .build()
        val entry = mapped(bare)
        assertNotNull("the person still sees that something arrived", entry)
        assertTrue(entry!!.withheld)
    }
}
