package app.uncomplace.capsule

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState

/**
 * The music card. A media session is only visible to an app that holds notification access, which
 * the capsule already needs, so this leans on the same grant instead of asking for a second one.
 */
class CapsuleMediaWatcher(
    private val context: Context,
    private val onMusic: (CapsuleActivity.Music?) -> Unit,
) {

    private val manager = context.getSystemService(MediaSessionManager::class.java)
    private val component = ComponentName(context, app.uncomplace.notify.RuleService::class.java)

    private var controller: MediaController? = null

    private val callback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = publish()

        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()

        override fun onSessionDestroyed() {
            controller = null
            onMusic(null)
        }
    }

    private val sessionsChanged =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers -> bind(controllers) }

    fun start() {
        runCatching {
            manager?.addOnActiveSessionsChangedListener(sessionsChanged, component)
            bind(manager?.getActiveSessions(component))
        }
    }

    fun stop() {
        runCatching {
            manager?.removeOnActiveSessionsChangedListener(sessionsChanged)
            controller?.unregisterCallback(callback)
        }
        controller = null
    }

    fun currentController(): MediaController? = controller

    private fun bind(controllers: List<MediaController>?) {
        val next = controllers?.firstOrNull()
        if (next?.sessionToken != controller?.sessionToken) {
            controller?.unregisterCallback(callback)
            controller = next
            next?.registerCallback(callback)
        }
        publish()
    }

    private fun publish() {
        val current = controller
        if (current == null) {
            onMusic(null)
            return
        }
        val state = current.playbackState?.state
        val playing = state == PlaybackState.STATE_PLAYING
        val metadata = current.metadata
        val title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
        val artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM)
            ?: ""
        if (title.isBlank()) {
            onMusic(null)
            return
        }
        onMusic(
            CapsuleActivity.Music(
                title = title,
                artist = artist,
                playing = playing,
                packageName = current.packageName,
            ),
        )
    }
}
