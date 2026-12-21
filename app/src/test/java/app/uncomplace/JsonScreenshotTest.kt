package app.uncomplace

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.data.InstalledApp
import app.uncomplace.data.SettingsStore
import app.uncomplace.data.ThemesetStore
import app.uncomplace.data.WidgetStore
import app.uncomplace.json.Capability
import app.uncomplace.json.JsonAppScreen
import app.uncomplace.json.JsonItem
import app.uncomplace.json.JsonKind
import app.uncomplace.json.JsonStore
import app.uncomplace.json.PromptBook
import app.uncomplace.perf.FrameStats
import app.uncomplace.ui.HomeScreen
import app.uncomplace.ui.HomeUiState
import app.uncomplace.ui.LocalSystemBars
import app.uncomplace.ui.LocalSystemGestures
import app.uncomplace.ui.settings.JsonScreen
import app.uncomplace.ui.settings.PromptBody
import app.uncomplace.ui.theme.LocalReducedMotion
import app.uncomplace.ui.theme.UncomplaceTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The JSON surfaces, rendered by the code the phone runs.
 *
 * These are the four places a document becomes something a person sees: the library that holds
 * them, a pasted widget and its tiles on the home screen, a JSON app opened full screen, and the
 * prompt the app hands to a model. They are recorded rather than compared, so the point of the
 * test is the picture: read it, and a line that touches a border, a label that does not fit or a
 * colour that vanishes into its ground is the failure.
 *
 *     ./gradlew testDebugUnitTest --tests '*JsonScreenshotTest*' -PrecordRoborazzi
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class JsonScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    /** A library with one of everything, so every row type is on screen at once. */
    private fun seededStore(): JsonStore {
        val store = JsonStore(context)
        store.items.toList().forEach { store.remove(it) }
        store.put(JsonItem("phone-status", "Phone status", JsonKind.WIDGET, WIDGET), "Applied Phone status")
        store.put(JsonItem("battery-settings", "Battery", JsonKind.FEATURE, FEATURE), "Applied Battery")
        store.put(JsonItem("power", "Power", JsonKind.APP, APP), "Applied Power")
        store.grant("power", Capability.LAUNCHER_SETTINGS)
        store.put(JsonItem("tidy", "Tidy", JsonKind.MOD, MOD), "Applied Tidy")
        return store
    }

    /** The library at a taller phone, so every section fits instead of being cut by the frame. */
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h900dp-xhdpi")
    fun jsonLibraryWithDocumentsInIt() {
        val store = seededStore()
        val settings = SettingsStore(context)
        val themes = ThemesetStore(context)
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            UncomplaceTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    PhoneFrame {
                        Surface(modifier = Modifier.fillMaxSize()) {
                            JsonScreen(
                                store = store,
                                settings = settings,
                                themes = themes,
                                appsCount = 12,
                                onBack = {},
                            )
                        }
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onRoot().captureRoboImage("../docs/screenshots/json-library.png")
    }

    @Test
    fun aPastedWidgetOnTheHomeScreen() {
        val store = seededStore()
        val settings = SettingsStore(context)
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            UncomplaceTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    PhoneFrame {
                        HomeScreen(
                            state = HomeUiState(
                                apps = SampleApps,
                                isLoading = false,
                                isDefaultLauncher = true,
                            ),
                            settings = settings,
                            widgets = WidgetStore(context),
                            frameStats = FrameStats(),
                            onLaunch = { _, _ -> },
                            onSetAsDefault = {},
                            onOpenAppInfo = {},
                            onUninstall = {},
                            json = store,
                        )
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onRoot().captureRoboImage("../docs/screenshots/json-home.png")
    }

    @Test
    fun aJsonAppOpened() {
        val store = seededStore()
        val settings = SettingsStore(context)
        val item = store.of(JsonKind.APP).first()
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            UncomplaceTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    PhoneFrame {
                        Surface(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background),
                        ) {
                            JsonAppScreen(
                                item = item,
                                appsCount = 12,
                                store = store,
                                settings = settings,
                                themes = ThemesetStore(context),
                                onClose = {},
                            )
                        }
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onRoot().captureRoboImage("../docs/screenshots/json-app.png")
    }

    @Test
    fun thePromptTheAppHandsToAModel() {
        // The dialog's own body, drawn in a phone-shaped frame: an AlertDialog is a separate
        // window, and a window cannot be captured from the rule that draws the screen.
        val wish = "a tile that turns the flashlight on and off"
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            UncomplaceTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    PhoneFrame {
                        Surface(modifier = Modifier.fillMaxSize()) {
                            Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                                PromptBody(
                                    kind = JsonKind.FEATURE,
                                    wish = wish,
                                    prompt = PromptBook.prompt(JsonKind.FEATURE, wish),
                                    onKind = {},
                                    onWish = {},
                                )
                            }
                        }
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onRoot().captureRoboImage("../docs/screenshots/json-prompt.png")
    }

    private companion object {
        val WIDGET = """
            {"schemaVersion":1,"kind":"widget","id":"phone-status","name":"Phone status","content":
              {"type":"column","gap":6,"children":[
                {"type":"row","gap":8,"children":[
                  {"type":"text","text":"{clock.time}","size":34,"bold":true,"weight":1},
                  {"type":"text","text":"{network.type}","size":12,"color":"muted","align":"end"}
                ]},
                {"type":"text","text":"{clock.date}","size":12,"color":"muted"},
                {"type":"divider"},
                {"type":"progress","bind":"battery.level","height":6},
                {"type":"row","gap":8,"children":[
                  {"type":"text","text":"Battery {battery.level}%","size":11,"color":"muted","weight":1},
                  {"type":"text","text":"{battery.charging}","size":11,"color":"muted"}
                ]}
              ]}}
        """.trimIndent()

        val FEATURE = """
            {"schemaVersion":1,"kind":"feature","id":"battery-settings","name":"Battery",
             "label":"Battery settings","actions":[{"type":"settings","screen":"battery"}]}
        """.trimIndent()

        val APP = """
            {"schemaVersion":1,"kind":"app","id":"power","name":"Power",
             "capabilities":["launcher.settings"],
             "start":"main",
             "screens":[
               {"id":"main","title":"Power","content":
                 {"type":"column","gap":10,"children":[
                   {"type":"text","text":"Battery","size":12,"color":"muted"},
                   {"type":"text","text":"{battery.level}%","size":48,"bold":true},
                   {"type":"progress","bind":"battery.level","height":8},
                   {"type":"text","text":"{battery.charging} · {network.type}","size":12,"color":"muted"},
                   {"type":"spacer","size":4},
                   {"type":"column","background":"surface","corner":18,"padding":14,
                    "tap":[{"type":"settings","screen":"battery"}],"children":[
                      {"type":"text","text":"Battery settings","size":16},
                      {"type":"text","text":"Opens Android's battery screen","size":11,"color":"muted"}
                    ]}
                 ]}}
             ]}
        """.trimIndent()

        val MOD = """
            {"schemaVersion":1,"kind":"mod","id":"tidy","name":"Tidy","ops":[
              {"op":"rename","package":"com.example.bank","label":"Bank"}
            ]}
        """.trimIndent()
    }
}

/**
 * A phone's system bars, as the launcher sees them.
 *
 * Robolectric reports zero insets, so without this every screen would render as if the phone had
 * no status bar and no gesture strip, and a layout that ignored them would look correct.
 */
@Composable
private fun PhoneFrame(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalSystemBars provides WindowInsets(top = 24.dp, bottom = 24.dp),
        LocalSystemGestures provides WindowInsets(left = 24.dp, right = 24.dp, bottom = 24.dp),
    ) {
        Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            content()
        }
    }
}

private val SampleApps: List<InstalledApp> = listOf(
    SampleApp("Amazon", 0xFFFF9900),
    SampleApp("Instagram", 0xFFE1306C),
    SampleApp("Keep Notes", 0xFFFBBC04),
    SampleApp("Maps", 0xFF34A853),
    SampleApp("Obsidian", 0xFF7C3AED),
    SampleApp("PhonePe", 0xFF5F259F),
    SampleApp("Photos", 0xFF4285F4),
    SampleApp("WhatsApp", 0xFF25D366),
)

private fun SampleApp(label: String, color: Long): InstalledApp = InstalledApp(
    componentName = ComponentName("app.uncomplace.sample", label.replace(" ", "")),
    label = label,
    icon = sampleIcon(color),
    isSystemApp = false,
    artworkCoverage = 1f,
)

private fun sampleIcon(color: Long) = Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888)
    .also { bitmap ->
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color.toInt() }
        canvas.drawRect(0f, 0f, 144f, 144f, paint)
    }
    .asImageBitmap()
