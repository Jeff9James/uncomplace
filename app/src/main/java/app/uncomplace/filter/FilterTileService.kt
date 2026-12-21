package app.uncomplace.filter

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import app.uncomplace.R

/**
 * The quick settings tile: one swipe and one tap, which is how both apps being matched let the
 * user reach the dimmer without opening anything.
 */
class FilterTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        val config = FilterStore.read(this)
        val next = config.copy(enabled = !config.enabled, manualOverride = false)
        FilterStore.write(this, next)
        if (next.enabled) FilterService.start(this)
        updateTile()
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        val config = FilterStore.read(this)
        tile.state = if (config.enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.filter_tile_label)
        tile.subtitle = if (config.enabled) {
            getString(R.string.filter_tile_subtitle_on, config.dimPercent)
        } else {
            getString(R.string.filter_tile_subtitle_off)
        }
        tile.updateTile()
    }
}
