package app.uncomplace

import androidx.test.core.app.ApplicationProvider
import app.uncomplace.rules.RuleStore
import app.uncomplace.rules.SkipEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The activity view is a log, so it has to be bounded and it has to be clearable. A log that grows
 * without a limit is a preferences file that grows without a limit.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ActivityHistoryTest {

    private val store: RuleStore by lazy { RuleStore(ApplicationProvider.getApplicationContext()) }

    @Test
    fun `what was skipped is kept newest first with the rule and the reason`() {
        store.clearSkipped()
        store.recordSkipped(
            listOf(
                SkipEntry(1_000L, "Quiet hours", "conditions did not match"),
                SkipEntry(2_000L, "Cooldown", "outside the batch window"),
            ),
        )
        assertEquals(2, store.skipped.size)
        // Newest first: the 2000 entry is the first line of the log.
        assertEquals("Cooldown", store.skipped.first().ruleName)
        assertEquals("outside the batch window", store.skipped.first().why)
        assertEquals("Quiet hours", store.skipped.last().ruleName)
    }

    @Test
    fun `the log stops at its cap`() {
        store.clearSkipped()
        repeat(250) { index ->
            store.recordSkipped(listOf(SkipEntry(index.toLong(), "Rule $index", "why $index")))
        }
        assertEquals(200, store.skipped.size)
        assertEquals("Rule 249", store.skipped.first().ruleName)
    }

    @Test
    fun `clearing it empties it`() {
        store.recordSkipped(listOf(SkipEntry(1L, "Rule", "why")))
        store.clearSkipped()
        assertTrue(store.skipped.isEmpty())
        assertTrue(store.skipped.isEmpty())
    }
}
