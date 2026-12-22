package app.uncomplace.onehanded

import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import app.uncomplace.R
import app.uncomplace.data.OneHandedStore
import app.uncomplace.flow.FlowAccessibilityService

/**
 * The quick settings tile: the one handed mode on and off from the shade, without opening
 * anything.
 *
 * It sets the same switch the settings page sets, "Over any app", and then tells the live overlay
 * to re-read it. That matters because the overlay is the only thing that draws the handle over
 * another app, and it belongs to the accessibility service: with the service off there is nothing
 * to turn on, so the tile sets the switch for next time and opens the page that turns the service
 * on, exactly as the settings switch does. It never claims to be on when it is not.
 *
 * Off means the overlay takes its windows away. The home screen keeps its own layer and keeps
 * drawing exactly what it drew before, which is why this tile is a switch and not a kill.
 */
class OneHandedTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        val store = OneHandedStore(this)
        val on = store.setup.overAnyApp
        // The switch is set first, so the state the tile shows is the state the overlay will read
        // the moment it is told to, even when the service is still off.
        store.edit { it.copy(overAnyApp = !on) }
        if (on) {
            FlowAccessibilityService.reloadOneHanded()
        } else if (FlowAccessibilityService.isEnabled(this)) {
            FlowAccessibilityService.reloadOneHanded()
        } else {
            openAccessibilitySettings()
        }
        updateTile()
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        val on = OneHandedStore(this).setup.overAnyApp
        val service = FlowAccessibilityService.isEnabled(this)
        tile.state = when {
            // An action that cannot happen yet is shown as unavailable, so a tap that can only
            // open a settings page does not look like a switch that did nothing.
            !service && !on -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Tile.STATE_UNAVAILABLE
            } else {
                Tile.STATE_INACTIVE
            }

            on -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }
        tile.label = getString(R.string.one_handed_tile_label)
        // A subtitle is Android 10 and later. Below it the tile carries the label and the state
        // only, which is what every tile on those phones does.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                !service -> getString(R.string.one_handed_tile_needs_service)
                on -> getString(R.string.one_handed_tile_on)
                else -> getString(R.string.one_handed_tile_off)
            }
        }
        tile.updateTile()
    }

    /**
     * The page that turns the accessibility service on. A tile is a service, so the intent needs
     * its own task; the shade collapses on its own when an activity comes up.
     */
    private fun openAccessibilitySettings() {
        runCatching {
            startActivity(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}
