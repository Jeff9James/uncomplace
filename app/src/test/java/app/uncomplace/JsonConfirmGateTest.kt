package app.uncomplace

import app.uncomplace.data.SettingsStore
import app.uncomplace.json.JsonAction
import app.uncomplace.json.JsonRunner
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The confirmation gate, on its own.
 *
 * A verb that sends something out of the phone, or reads something in, must ask before it runs and
 * must not run when it is not confirmed. The grant alone is not enough: the person has to have read
 * a sentence that names the target.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class JsonConfirmGateTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private fun runner(
        granted: Set<String>,
        confirmed: Set<String>,
        onNeedConfirm: (String, String) -> Unit,
    ) = JsonRunner(
        context = context,
        settings = SettingsStore(context),
        themes = null,
        capabilities = granted,
        confirmed = confirmed,
        onNeedConfirm = onNeedConfirm,
    )

    @Test
    fun `an unconfirmed post asks instead of sending`() {
        var asked: Pair<String, String>? = null
        runner(setOf("network.post"), emptySet()) { verb, sentence -> asked = verb to sentence }
            .run(JsonAction.Post("https://example.com/hook", "{}"))
        assertEquals("network.post", asked?.first)
        assertTrue("the sentence names the target: ${asked?.second}", asked?.second.orEmpty().contains("example.com"))
    }

    @Test
    fun `a confirmed verb does not ask again`() {
        var asked = false
        runner(setOf("sms.send"), setOf("sms.send")) { _, _ -> asked = true }
            .run(JsonAction.Sms("+10000000000", "hi"))
        assertTrue("a confirmed verb must not ask twice", !asked)
    }

    @Test
    fun `a verb without the grant never reaches the confirm`() {
        var asked = false
        runner(emptySet(), emptySet()) { _, _ -> asked = true }
            .run(JsonAction.Post("https://example.com/hook", "{}"))
        assertTrue("no grant, no confirm prompt", !asked)
    }
}
