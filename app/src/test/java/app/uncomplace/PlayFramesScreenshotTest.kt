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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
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
import app.uncomplace.data.InstalledApp
import app.uncomplace.data.ThemesetStore
import app.uncomplace.ui.components.HomePreview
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

    /**
     * Taller than the class default: five cards plus the withheld row need the room, and a cut-off
     * withheld row is the one thing this frame exists to show.
     */
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h860dp-xhdpi")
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
                            entry("messages", "Messages", "Asha Menon", "Reached home, call when you are free.", "Asha Menon", reply = true),
                            entry("mail", "Gmail", "Play Console", "Your release is live on internal testing.", null),
                            entry("music", "Spotify", "Midnight City", "M83, Hurry Up, We're Dreaming", null, picture = true),
                            entry("bank", "HDFC Bank", "Card alert", "2,499.00 spent at Blue Tokai Coffee.", null),
                            entry("keep", "Keep Notes", "Groceries", "Coffee, oats, olive oil.", null),
                            // The row no other launcher in the listing can show: a notification the
                            // phone keeps to itself until it is unlocked.
                            entry("locked", "Bank", null, null, null, withheld = true),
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
                Box(modifier = Modifier.fillMaxSize()) {
                    HomePreview(
                        themeset = ThemesetStore(context).builtIns.first { it.id == "default" },
                        apps = sampleApps(),
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.35f)),
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 300.dp),
                    ) {
                        CapsuleCard(
                            activity = CapsuleActivity.Timer(
                                label = "Focus session",
                                endsAtMillis = now + 18 * 60 * 1000L,
                                countingUp = false,
                                startedAtMillis = now - 7 * 60 * 1000L,
                                packageName = "com.example.clock",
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

/**
 * The ground the frames sit on: the theme's own colours, top to bottom, never black.
 *
 * A lock panel is drawn over the wallpaper and a capsule over the home screen, so a frame on a
 * black field is a picture of something his phone never shows. This is the theme's palette in a
 * vertical wash, which is what the wallpaper is under a dimmed panel.
 */
@Composable
private fun ThemedGround(
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        scheme.primary.copy(alpha = 0.55f),
                        scheme.surface.copy(alpha = 0.92f),
                        scheme.background,
                    ),
                ),
            ),
        contentAlignment = contentAlignment,
    ) {
        content()
    }
}

/** Twelve icons for the home screen behind the capsule, drawn the way the app draws a fixture. */
private fun sampleApps(): List<InstalledApp> = listOf(
    "Lightroom" to 0xFF001E36,
    "Amazon" to 0xFFFF9900,
    "Maps" to 0xFF34A853,
    "Photos" to 0xFF4285F4,
    "Keep" to 0xFFFBBC04,
    "Obsidian" to 0xFF7C3AED,
    "PhonePe" to 0xFF5F259F,
    "WhatsApp" to 0xFF25D366,
    "Instagram" to 0xFFE1306C,
    "Play Store" to 0xFF34A853,
    "Settings" to 0xFF9AA0A6,
    "Mail" to 0xFFEA4335,
).mapIndexed { index, (label, colour) ->
    InstalledApp(
        componentName = android.content.ComponentName("app.sample", "App" + index),
        label = label,
        icon = monogram(label, colour),
        isSystemApp = false,
        artworkCoverage = 1f,
    )
}

/**
 * An icon that reads as an app: the theme's rounded plate with the app's own initial on it.
 *
 * A flat colour tile is a fixture, and a store screenshot full of flat colour tiles reads as a
 * launcher that cannot draw icons. A monogram is drawn, not borrowed, so nothing here is artwork
 * that belongs to someone else, and at a glance the row looks like a phone's home screen.
 */
private fun monogram(label: String, colour: Long) = android.graphics.Bitmap
    .createBitmap(144, 144, android.graphics.Bitmap.Config.ARGB_8888)
    .also { bitmap ->
        val canvas = android.graphics.Canvas(bitmap)
        canvas.drawRoundRect(
            0f,
            0f,
            144f,
            144f,
            34f,
            34f,
            android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = colour.toInt()
            },
        )
        // Ink that reads on the plate: white on a dark one, near-black on a light one.
        val luminance = (0.299 * ((colour shr 16) and 0xFF) +
            0.587 * ((colour shr 8) and 0xFF) +
            0.114 * (colour and 0xFF)) / 255.0
        val ink = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = if (luminance > 0.6) 0xFF1A1A1A.toInt() else 0xFFFFFFFF.toInt()
            textSize = 78f
            textAlign = android.graphics.Paint.Align.CENTER
            typeface = android.graphics.Typeface.create(
                android.graphics.Typeface.SANS_SERIF,
                android.graphics.Typeface.BOLD,
            )
        }
        val metrics = ink.fontMetrics
        canvas.drawText(
            label.take(1).uppercase(),
            72f,
            72f - (metrics.ascent + metrics.descent) / 2f,
            ink,
        )
    }
    .asImageBitmap()

/** One flat plate, kept for anything that needs a plate without a mark. */
private fun plate(colour: Long) = android.graphics.Bitmap
    .createBitmap(144, 144, android.graphics.Bitmap.Config.ARGB_8888)
    .also { bitmap ->
        android.graphics.Canvas(bitmap).drawRect(
            0f,
            0f,
            144f,
            144f,
            android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = colour.toInt()
            },
        )
    }
    .asImageBitmap()
