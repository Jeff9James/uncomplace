package app.uncomplace.privacy

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import app.uncomplace.R

/** One tap from the shade, the same way the filter has one. */
class PrivacyVeilTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        val store = PrivacyVeilStore(this)
        val next = store.update { it.copy(enabled = !it.enabled) }
        if (next.enabled) PrivacyVeilService.start(this) else PrivacyVeilService.stop(this)
        updateTile()
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        val config = PrivacyVeilStore.read(this)
        tile.state = if (config.enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.privacy_tile_label)
        tile.subtitle = if (config.enabled) {
            getString(R.string.privacy_tile_subtitle_on, config.blockingAngle)
        } else {
            getString(R.string.privacy_tile_subtitle_off)
        }
        tile.updateTile()
    }
}
