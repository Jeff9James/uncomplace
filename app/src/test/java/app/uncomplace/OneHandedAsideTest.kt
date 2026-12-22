package app.uncomplace

import app.uncomplace.onehanded.OneHandedAside
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * When the ring keeps out of the way, and which reason wins.
 *
 * The overlay draws over every app, so stepping aside is the only thing standing between the
 * handle and a game's controls. The order is the rule: the lock screen beats everything, a chosen
 * app beats a video, a video beats landscape.
 */
class OneHandedAsideTest {

    @Test
    fun theLockScreenBeatsEveryOtherReason() {
        assertEquals(
            OneHandedAside.LockScreen,
            OneHandedAside.of(
                foreground = "com.game",
                chosen = listOf("com.game"),
                landscape = true,
                keyguard = true,
                fullScreenVideo = true,
            ),
        )
    }

    @Test
    fun aChosenAppStepsAside() {
        assertEquals(
            OneHandedAside.ChosenApp,
            OneHandedAside.of("com.game", listOf("com.game"), false, false, false),
        )
        // A package name is a filesystem name, so the case is not promised either way.
        assertEquals(
            OneHandedAside.ChosenApp,
            OneHandedAside.of("COM.Game", listOf("com.game"), false, false, false),
        )
    }

    @Test
    fun aVideoInFullScreenStepsAside() {
        assertEquals(
            OneHandedAside.FullScreenVideo,
            OneHandedAside.of("com.video", emptyList(), false, false, true),
        )
    }

    @Test
    fun landscapeStepsAside() {
        assertEquals(
            OneHandedAside.Landscape,
            OneHandedAside.of("com.chat", emptyList(), true, false, false),
        )
    }

    @Test
    fun anOrdinaryAppDoesNot() {
        assertNull(OneHandedAside.of("com.chat", listOf("com.game"), false, false, false))
        assertNull(OneHandedAside.of(null, listOf("com.game"), false, false, false))
    }
}
