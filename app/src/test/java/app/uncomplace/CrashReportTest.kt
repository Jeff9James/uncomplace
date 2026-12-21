package app.uncomplace

import android.content.Context
import android.os.Build
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import app.uncomplace.crash.CrashLog
import app.uncomplace.ui.crash.CrashReportScreen
import app.uncomplace.ui.theme.UncomplaceTheme
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The crash catcher, and the screen that shows what it caught.
 *
 * The launcher died twice on his phone with nothing to read afterwards, so the handler is the
 * part of this release that has to work when everything else did not: it runs on the way out of a
 * process that is already dying, writes what it saw, and the next launch shows it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class CrashReportTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private val sampleTrace = """
        uncomplace crash
        when     2026-12-21 12:00:00
        version  0.9.3 (33)
        android  14 (API 34)
        model    samsung SM-M176B (m17x)
        abis     arm64-v8a, armeabi-v7a
        thread   main

        java.lang.IllegalStateException: the launcher could not start
            at app.uncomplace.ui.HomeViewModel.<init>(HomeViewModel.kt:41)
            at app.uncomplace.MainActivity.onCreate(MainActivity.kt:70)
    """.trimIndent()

    @Test
    fun theReportCarriesTheDeviceAndTheTrace() {
        CrashLog.clear(context)
        CrashLog.record(context, Thread.currentThread(), IllegalStateException("the launcher could not start"))

        val report = CrashLog.read(context)
        assertNotNull("nothing was written for the next launch to read", report)
        val text = report!!
        assertTrue("the trace is not in the report", text.contains("java.lang.IllegalStateException"))
        assertTrue("the API level is not in the report", text.contains("API " + Build.VERSION.SDK_INT))
        assertTrue("the model is not in the report", text.contains(Build.MODEL))
        assertTrue("the app version is not in the report", text.contains(BuildConfig.VERSION_NAME))
        assertTrue("the abis are not in the report", text.contains(Build.SUPPORTED_ABIS.first()))
    }

    @Test
    fun aClearedReportIsGoneForTheNextLaunch() {
        CrashLog.record(context, Thread.currentThread(), IllegalStateException("boom"))
        assertNotNull(CrashLog.read(context))
        CrashLog.clear(context)
        assertNull("a cleared report must not come back", CrashLog.read(context))
    }

    @Test
    fun theHandlerIsInstalled() {
        CrashLog.install(context)
        assertNotNull(
            "the app installs its own handler, or a crash leaves nothing behind",
            Thread.getDefaultUncaughtExceptionHandler(),
        )
    }

    @Test
    fun theReportScreenShowsTheTraceAndClearsIt() {
        var cleared = false
        composeRule.setContent {
            UncomplaceTheme {
                CrashReportScreen(report = sampleTrace, onContinue = { cleared = true })
            }
        }
        composeRule.onNodeWithText("The launcher closed on the last launch").assertExists()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("../docs/screenshots/crash-report.png")
        composeRule.onNodeWithText("Clear it and open the launcher").performClick()
        assertTrue("the continue button has to clear the report and open the launcher", cleared)
    }
}
