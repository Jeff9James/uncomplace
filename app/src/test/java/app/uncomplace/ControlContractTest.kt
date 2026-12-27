package app.uncomplace

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.data.Control
import app.uncomplace.data.ControlRule
import app.uncomplace.data.Controls
import app.uncomplace.data.Modal
import app.uncomplace.data.Themeset
import app.uncomplace.data.ThemesetStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The control contract: every component in the app, under every built-in theme.
 *
 * A theme used to stop at the home screen, which is why a settings page in three themes was the
 * same Material page in three palettes. The fix is not a one-off restyle of a few controls, it is
 * a list of components and a rule for each of them in each theme, checked here. Adding a control
 * next month without a rule for the terminal and the pixel theme fails this test, which is the
 * only thing that stops the app drifting back to a paint job.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ControlContractTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val builtIns: List<Themeset> get() = ThemesetStore(context).builtIns

    @Test
    fun everyBuiltInThemeSaysWhatHappensBehindAModal() {
        // A dialog that does not separate itself from the page is two things competing for the
        // same attention. Each theme answers it in its own language, so the answers must differ.
        for (theme in builtIns) {
            assertTrue(
                "${theme.id} names a modal scrim this build cannot draw: ${theme.controls.modal.scrim}",
                theme.controls.modal.scrim in Modal.SCRIMS,
            )
            assertTrue(
                "${theme.id} scrims the page by ${theme.controls.modal.amount}, which is no change at all",
                theme.controls.modal.amount > 0.1f,
            )
            assertTrue("${theme.id} has no note explaining its modal rule", theme.controls.modal.note.isNotBlank())
        }
        val scrims = builtIns.map { it.controls.modal.scrim }.toSet()
        assertEquals("the themes all scrim the same way, so none of them has a language here: $scrims",
            builtIns.size, scrims.size)
    }

    @Test
    fun theModalRuleSurvivesARoundTrip() {
        val controls = builtIns.first().controls
        val again = Controls.fromJson(controls.toJson())
        assertEquals(controls.modal, again.modal)
    }

    @Test
    fun everyControlHasARuleInEveryBuiltInTheme() {
        val gaps = builtIns.flatMap { theme ->
            theme.controls.gaps().map { "${theme.id}: ${it.id}" }
        }
        assertTrue(
            "components with no rule in a theme: ${gaps.joinToString()}. " +
                "A control a theme does not describe is a control that falls back to Material.",
            gaps.isEmpty(),
        )
    }

    @Test
    fun theContractCoversTheComponentsTheAppActuallyHas() {
        // The list is the contract, so it is asserted by name rather than counted: a component that
        // quietly leaves the list would take its rule with it.
        val named = Control.entries.map { it.id }.toSet()
        assertTrue(
            "the contract lost a component: $named",
            named.containsAll(
                // Fifteen, one for each component the app draws. Every name that was here and is
                // gone now was a rule for something nothing drew: the dock, the search field, the
                // footer band, the one-handed layer and its ring, the live block, the drawer row,
                // the icon button, the app label and its second line.
                listOf(
                    "topBar", "settingsHubRow", "settingsRow", "toggle",
                    "sliderRail", "sliderKnob", "segmentedChips", "primaryButton",
                    "secondaryButton", "banner", "dialog", "sheet", "appTile",
                    "clock", "toast",
                ),
            ),
        )
        assertEquals("no component is listed twice", named.size, Control.entries.size)
    }

    @Test
    fun aThemeThatLeavesAControlOutIsReported() {
        // The failure this test exists for, exercised: a theme with a default rule and nothing else
        // is missing every control, and the gap list names them.
        val thin = Themeset.fromJson(
            """{"id":"thin","controls":{"default":{"surface":"panel","edge":"rule"}}}""",
        )
        assertEquals(Control.entries.size, thin.controls.gaps().size)
        assertFalse("a theme with no controls block has no rules", Themeset.Default.controls.declares(Control.TOGGLE))
    }

    @Test
    fun everyRuleNamesSomethingThisBuildCanDraw() {
        builtIns.forEach { theme ->
            Control.entries.forEach { control ->
                val rule = theme.controls.of(control)
                assertTrue(
                    "${theme.id} ${control.id}: surface ${rule.surface}",
                    rule.surface in ControlRule.SURFACES,
                )
                assertTrue("${theme.id} ${control.id}: edge ${rule.edge}", rule.edge in ControlRule.EDGES)
                assertTrue("${theme.id} ${control.id}: light ${rule.light}", rule.light in ControlRule.LIGHTS)
                assertTrue("${theme.id} ${control.id}: shadow ${rule.shadow}", rule.shadow in ControlRule.SHADOWS)
                assertTrue("${theme.id} ${control.id}: tint ${rule.tint}", rule.tint in ControlRule.TINTS)
                assertTrue("${theme.id} ${control.id}: shape ${rule.shape}", rule.shape in ControlRule.SHAPES)
                assertTrue("${theme.id} ${control.id}: radius", rule.radiusDp in 0f..48f)
                assertTrue("${theme.id} ${control.id}: height", rule.heightDp in 0f..400f)
                assertTrue("${theme.id} ${control.id}: inset", rule.insetDp in 0f..48f)
                assertTrue(
                    "${theme.id} ${control.id}: type role ${rule.type}",
                    rule.type in app.uncomplace.data.TypeStyle.RAMP_ROLES,
                )
            }
        }
    }

    @Test
    fun everyThemeHasItsOwnControlLanguage() {
        // Three themes that describe the same toggle three different ways is the whole point. If
        // two built-in themes agree on the surface of every control, one of them is a palette.
        val languages = builtIns.map { theme ->
            theme.id to Control.entries.map { theme.controls.of(it).surface }.joinToString()
        }.toMap()
        val glass = languages.getValue("liquid-glass")
        val terminal = languages.getValue("hacker-terminal")
        val pixel = languages.getValue("pixelated")
        assertTrue("liquid glass is not glass", glass.startsWith(ControlRule.SURFACE_GLASS))
        assertTrue("hacker terminal is not a terminal", terminal.startsWith(ControlRule.SURFACE_TERMINAL))
        assertTrue("pixelated is not blocky", pixel.startsWith(ControlRule.SURFACE_BLOCK))
        assertTrue(glass != terminal && terminal != pixel && glass != pixel)
    }

    @Test
    fun theControlsAndTheRampSurviveARoundTrip() {
        builtIns.forEach { theme ->
            val again = Themeset.fromJson(theme.toJson().toString())
            Control.entries.forEach { control ->
                assertEquals(
                    "${theme.id} ${control.id} changed on the way out and back",
                    theme.controls.of(control),
                    again.controls.of(control),
                )
            }
            assertEquals("${theme.id} lost its ramp", theme.type.ramp, again.type.ramp)
            assertTrue("${theme.id} reported ${again.ignoredFields}", again.ignoredFields.isEmpty())
        }
    }

    @Test
    fun everyRampRoleIsASizeTheAppCanSet() {
        builtIns.forEach { theme ->
            theme.type.ramp.forEach { (role, size) ->
                assertTrue(
                    "${theme.id} sets $role to $size sp, outside what a phone can draw",
                    size in 8f..160f,
                )
            }
            assertTrue("${theme.id} declares no ramp at all", theme.type.ramp.isNotEmpty())
        }
    }

    @Test
    fun aControlTheThemeDoesNotNameUsesTheThemesOwnDefault() {
        val theme = Themeset.fromJson(
            """{"id":"x","controls":{"default":{"surface":"block","shape":"square","radiusDp":0}}}""",
        )
        val rule = theme.controls.of(Control.DIALOG)
        assertEquals(ControlRule.SURFACE_BLOCK, rule.surface)
        assertEquals(ControlRule.SHAPE_SQUARE, rule.shape)
        assertEquals(0f, rule.radiusDp, 0.001f)
        assertEquals("a rule that says nothing about type still has one", "body", rule.type)
    }

    @Test
    fun anUnknownControlOrValueIsIgnoredRatherThanFatal() {
        val theme = Themeset.fromJson(
            """{"id":"x","controls":{"default":{"surface":"velvet"},"notAControl":{"surface":"glass"}}}""",
        )
        assertEquals(Control.entries.size, theme.controls.gaps().size)
        assertEquals(ControlRule.SURFACE_NONE, theme.controls.default.surface)
    }
}
