package app.uncomplace.onehanded

import app.uncomplace.data.OneHandedStepAside

/**
 * The reasons the ring keeps out of the way, and the order they win in.
 *
 * Sensu steps aside in games, full-screen video, landscape, on the lock screen and in the apps a
 * person picks. Four of those are readable from here and one is a list; the order matters because
 * a game in landscape is both a game and landscape, and the lock screen beats everything.
 */
enum class OneHandedAside {
    LockScreen,
    ChosenApp,
    FullScreenVideo,
    Landscape,
    ;

    companion object {

        fun of(
            foreground: String?,
            chosen: List<String>,
            landscape: Boolean,
            keyguard: Boolean,
            fullScreenVideo: Boolean,
        ): OneHandedAside? = when {
            keyguard -> LockScreen
            OneHandedStepAside.blocks(chosen, foreground) -> ChosenApp
            fullScreenVideo -> FullScreenVideo
            landscape -> Landscape
            else -> null
        }
    }
}
