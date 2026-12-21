package app.uncomplace

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * One accessibility service, one notification listener.
 *
 * Each extra one is another permission the user has to grant in the phone's own settings, another
 * "is running" notice, and another component that can go stale. The lock screen's tab and the
 * rules' notification access both used to arrive as services of their own; both now run through
 * the one service that already holds the capability, and this test is what keeps it that way
 * instead of trusting a merge.
 *
 * The source manifest is read rather than the packaged one: Robolectric does not expose the merged
 * manifest as an asset, and the declarations this test is about are written in the source file.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ManifestServicesTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun manifestText(): String {
        val candidates = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml"),
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: error("AndroidManifest.xml not found from ${File(".").absolutePath}")
        return file.readText()
    }

    /** The <service> blocks, split so a uses-permission line can never be counted as one. */
    private fun serviceBlocks(): List<String> =
        manifestText().split("<service").drop(1).map { it.substringBefore("</service>") }

    private fun servicesDeclaring(permission: String): List<String> =
        serviceBlocks().filter { it.contains(permission) }
            .map { block ->
                Regex("android:name=\"([^\"]+)\"").find(block)?.groupValues?.get(1) ?: "?"
            }

    @Test
    fun exactlyOneAccessibilityService() {
        val services = servicesDeclaring("BIND_ACCESSIBILITY_SERVICE")
        assertEquals(
            "the app must declare exactly one accessibility service, found $services",
            1,
            services.size,
        )
        assertTrue(
            "the accessibility service must be Flow's: $services",
            services.single().contains("flow"),
        )
    }

    @Test
    fun exactlyOneNotificationListener() {
        val services = servicesDeclaring("BIND_NOTIFICATION_LISTENER_SERVICE")
        assertEquals(
            "the app must declare exactly one notification listener, found $services",
            1,
            services.size,
        )
        assertTrue(
            "the notification listener must be the rules service: $services",
            services.single().contains("notify"),
        )
    }
}
