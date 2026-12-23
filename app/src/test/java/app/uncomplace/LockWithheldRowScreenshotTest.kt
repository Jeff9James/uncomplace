package app.uncomplace

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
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
 * The withheld row beside a normal one, drawn by the panel's own card.
 *
 * The point of the frame is spacing: a locked row that collapses, or that is taller or shorter
 * than the rows around it, reads as a broken card rather than as a notification the phone is
 * keeping to itself. Both entries here are synthetic.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h740dp-xhdpi")
class LockWithheldRowScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun theWithheldRow() {
        val settings = LockSettingsStore(context)
        composeRule.setContent {
            UncomplaceTheme {
                Frame {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        NotificationCard(
                            entry = LockNotification(
                                key = "synthetic-open",
                                packageName = "com.example.synthetic",
                                appLabel = "Messages",
                                title = "Synthetic sender",
                                text = "Synthetic body, shown because the phone is unlocked.",
                                person = "Synthetic sender",
                                postedAt = System.currentTimeMillis(),
                                hasPicture = false,
                                canDismiss = true,
                                canOpen = true,
                                canReply = true,
                            ),
                            settings = settings,
                            accent = MaterialTheme.colorScheme.primary,
                            onOpen = {},
                            onFilter = {},
                        )
                        NotificationCard(
                            entry = LockNotification(
                                key = "synthetic-withheld",
                                packageName = "com.example.synthetic",
                                appLabel = "Messages",
                                title = null,
                                text = null,
                                person = null,
                                postedAt = System.currentTimeMillis(),
                                hasPicture = false,
                                canDismiss = true,
                                canOpen = false,
                                canReply = false,
                                withheld = true,
                            ),
                            settings = settings,
                            accent = MaterialTheme.colorScheme.primary,
                            onOpen = {},
                            onFilter = {},
                        )
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onRoot().captureRoboImage("../docs/screenshots/lock-withheld-row.png")
    }
}

@Composable
private fun Frame(content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.Box(
        modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.86f)),
    ) {
        content()
    }
}
