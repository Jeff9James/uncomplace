package app.uncomplace

import app.uncomplace.json.JsonRegistry
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Holds docs/JSON-API-COVERAGE.md to the registry.
 *
 * The page is the contract a person reads before they ask a model for a document, so a verb that
 * exists in the code and not on the page is a promise the app cannot keep, and a verb on the page
 * that no longer exists is a lie. This test fails on either.
 */
class JsonCoverageDocTest {

    private val document: String by lazy { File("../docs/JSON-API-COVERAGE.md").readText() }

    @Test
    fun `every verb in the registry is on the coverage page`() {
        val missing = JsonRegistry.verbs.map { it.id }.filterNot { document.contains("`$it`") }
        assertTrue("verbs missing from the page: $missing", missing.isEmpty())
    }

    @Test
    fun `every unbuildable row says why`() {
        val silent = JsonRegistry.verbs
            .filter { it.status == JsonRegistry.Status.NotBuildable && it.note.isBlank() }
            .map { it.id }
        assertTrue("rows with no reason: $silent", silent.isEmpty())
    }

    @Test
    fun `the page counts match the registry`() {
        val (built, partial, unbuildable) = JsonRegistry.counts()
        assertTrue(
            "the page should say $built built, $partial partial, $unbuildable not buildable",
            document.contains("**$built built, $partial partial, $unbuildable not buildable"),
        )
    }
}
