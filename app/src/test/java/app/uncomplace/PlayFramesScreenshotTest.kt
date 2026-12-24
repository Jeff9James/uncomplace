package app.uncomplace

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.capsule.CapsuleActivity
import app.uncomplace.capsule.CapsuleCard
import app.uncomplace.capsule.CapsuleLookSettings
import app.uncomplace.capsule.CapsuleMirror
import app.uncomplace.lock.LockNotification
import app.uncomplace.lock.LockSettingsStore
import app.uncomplace.lock.NotificationCard
import app.uncomplace.ui.theme.UncomplaceTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The two frames the Play listing was still missing.
 *
 * The twelve frames in the kit cover the home screens and the settings pages. Play's listing had no
 * picture of the two surfaces that make this launcher different: the lock panel's notification list
 * and the capsule. Both are drawn here by the app's own components with synthetic data, so nothing
 * private and nothing real is in the picture.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h740dp-xhdpi")
class PlayFramesScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private fun entry(
        key: String,
        app: String,
        title: String?,
        text: String?,
        person: String?,
        picture: Boolean = false,
        withheld: Boolean = false,
        reply: Boolean = false,
    ) = LockNotification(
        key = key,
        packageName = "com.example." + key,
        appLabel = app,
        title = title,
        text = text,
        person = person,
        postedAt = System.currentTimeMillis(),
        hasPicture = picture,
        canDismiss = true,
        canOpen = !withheld,
        canReply = reply,
        withheld = withheld,
    )

    @Test
    fun theLockPanelNotificationList() {
        val settings = LockSettingsStore(context)
        composeRule.setContent {
            UncomplaceTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.88f)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(
                            entry("messages", "Messages", "Asha", "Reached home, call when free.", "Asha", reply = true),
                            entry("mail", "Gmail", "Play Console", "Your release is live on internal testing.", null),
                            entry("music", "Spotify", "Now playing", "A track is playing on this phone.", null, picture = true),
                            entry("bank", "Bank", null, null, null, withheld = true),
                        ).forEach { item ->
                            NotificationCard(
                                entry = item,
                                settings = settings,
                                accent = MaterialTheme.colorScheme.primary,
                                onOpen = {},
                                onFilter = {},
                            )
                        }
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onRoot().captureRoboImage("../docs/screenshots/lock-panel-list.png")
    }

    @Test
    fun theCapsuleWithMusic() {
        val look = CapsuleLookSettings(context)
        val mirror = CapsuleMirror(context)
        val now = System.currentTimeMillis()
        composeRule.setContent {
            UncomplaceTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF101014)),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Box(modifier = Modifier.padding(top = 24.dp)) {
                        CapsuleCard(
                            activity = CapsuleActivity.Music(
                                title = "Synthetic track",
                                artist = "Synthetic artist",
                                playing = true,
                                packageName = "com.example.player",
                            ),
                            now = now,
                            look = look,
                            landscape = false,
                            mirrorOpen = false,
                            mirror = mirror,
                            onAction = {},
                            onCollapse = {},
                            onReply = { _, _ -> },
                            onReplyFocus = {},
                            onOpenMirror = {},
                            onCloseMirror = {},
                        )
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onRoot().captureRoboImage("../docs/screenshots/capsule-music.png")
    }
}
