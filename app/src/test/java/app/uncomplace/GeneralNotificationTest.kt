package app.uncomplace

import android.app.Notification
import app.uncomplace.capsule.general.GeneralNotifications
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The two rules the general notification card lives by.
 *
 * The first is which notifications reach the capsule at all: before this card, everything that was
 * not a call, a message, a download, a timer or music was dropped on the floor. The second is what
 * one of them is allowed to say, which is the notification's own visibility and not this app's
 * choice. A capsule draws over every app and over the lock screen, so it has to obey the same rule
 * a lock screen does.
 */
class GeneralNotificationTest {

    private fun qualifies(
        packageName: String = "com.example.bank",
        category: String? = null,
        flags: Int = 0,
        title: String = "Money in",
        text: String = "40 from Sam",
    ): Boolean = GeneralNotifications.qualifies(
        packageName = packageName,
        ownPackage = "app.uncomplace",
        category = category,
        flags = flags,
        hasTitle = title.isNotBlank(),
        hasText = text.isNotBlank(),
    )

    private fun content(
        visibility: Int = Notification.VISIBILITY_PUBLIC,
        publicTitle: String? = null,
        publicText: String? = null,
        locked: Boolean = false,
    ) = GeneralNotifications.contentFor(
        appLabel = "Bank",
        title = "Money in",
        text = "40 from Sam",
        visibility = visibility,
        publicTitle = publicTitle,
        publicText = publicText,
        locked = locked,
    )

    @Test
    fun `a notification the capsule has no card for still reaches it`() {
        assertTrue(qualifies())
    }

    @Test
    fun `a title alone is enough`() {
        assertTrue(qualifies(text = ""))
    }

    @Test
    fun `our own notifications are not shown back to us`() {
        assertFalse(qualifies(packageName = "app.uncomplace"))
    }

    @Test
    fun `an empty notification is not a card`() {
        assertFalse(qualifies(title = "", text = ""))
    }

    @Test
    fun `a group summary is a line about other notifications, not one`() {
        assertFalse(qualifies(flags = Notification.FLAG_GROUP_SUMMARY))
    }

    @Test
    fun `a transport notification belongs to the music card`() {
        assertFalse(qualifies(category = Notification.CATEGORY_TRANSPORT))
    }

    @Test
    fun `a public notification shows its title and its text`() {
        val card = content()
        assertEquals("Bank", card?.appLabel)
        assertEquals("Money in", card?.title)
        assertEquals("40 from Sam", card?.text)
    }

    @Test
    fun `a secret notification is never drawn`() {
        assertNull(content(visibility = Notification.VISIBILITY_SECRET))
    }

    @Test
    fun `a private notification shows the public version its app published`() {
        val card = content(
            visibility = Notification.VISIBILITY_PRIVATE,
            publicTitle = "Bank",
            publicText = "New notification",
            locked = true,
        )
        assertEquals("Bank", card?.title)
        assertEquals("New notification", card?.text)
    }

    @Test
    fun `a private notification with no public version shows only the app while locked`() {
        val card = content(visibility = Notification.VISIBILITY_PRIVATE, locked = true)
        assertEquals("Bank", card?.appLabel)
        assertEquals("", card?.title)
        assertEquals("", card?.text)
    }

    @Test
    fun `a private notification shows its content on an unlocked phone`() {
        val card = content(visibility = Notification.VISIBILITY_PRIVATE, locked = false)
        assertEquals("Money in", card?.title)
        assertEquals("40 from Sam", card?.text)
    }
}
