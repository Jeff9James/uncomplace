package app.uncomplace

import app.uncomplace.json.Facts
import app.uncomplace.patterns.Patterns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Every regular expression the app owns, compiled.
 *
 * Android 16 replaced the regex engine with a stricter ICU one, and it rejects patterns the older
 * engine took: the launcher shipped a pattern that escaped its opening brace and left the closing
 * one bare, and that pattern threw from a static initializer while the home screen was building
 * its first frame. The process died before a splash, on a clean install, with no receiver, no
 * permission and no minification involved.
 *
 * A pattern is compiled the moment its Regex is constructed, so reading [Patterns.all] is the
 * whole test: if the engine the build runs on rejects one, this fails here instead of on a phone.
 * It runs under Robolectric on the newest API level the suite covers, which is the engine that
 * broke it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PatternsTest {

    @Test
    fun everyPatternCompiles() {
        val patterns = Patterns.all
        assertTrue("the app owns no patterns at all, which cannot be right", patterns.isNotEmpty())
        patterns.forEach { pattern ->
            // Constructing it compiles it; using it proves the compiled form is usable.
            pattern.containsMatchIn("uncomplace 123456 {apps.count} #FF2E88 https://example.com")
        }
    }

    /** The pattern that killed the launcher, held to the shape it is for. */
    @Test
    fun theBindingTokenFillsAndLeavesUnknownNamesEmpty() {
        val facts = Facts(deviceModel = "SM-M076B")
        assertEquals("SM-M076B", facts.fill("{device.model}"))
        assertEquals("a  b", facts.fill("a {not.a.binding} b"))
    }

    /** A token is letters, digits, dot and underscore: anything else is left as written. */
    @Test
    fun aBraceThatIsNotATokenIsLeftAlone() {
        val facts = Facts(deviceModel = "SM-M076B")
        assertEquals("{a b}", facts.fill("{a b}"))
        assertEquals("{a:b}", facts.fill("{a:b}"))
    }
}
