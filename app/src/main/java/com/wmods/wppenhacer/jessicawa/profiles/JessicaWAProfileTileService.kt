package com.wmods.wppenhacer.jessicawa.profiles

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.wmods.wppenhacer.R

/**
 * Android Quick Settings Tile allowing 1-tap Privacy Profile cycling directly from the system shade.
 */
class JessicaWAProfileTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        PrivacyProfileManager.cycleNextProfile(applicationContext)
        updateTile()
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        val active = PrivacyProfileManager.getActiveProfile(applicationContext)
        tile.label = getString(R.string.jessicawa_tile_label)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = active.name
        }
        tile.state = if (active.id == PrivacyProfileManager.NORMAL.id) {
            Tile.STATE_INACTIVE
        } else {
            Tile.STATE_ACTIVE
        }
        tile.updateTile()
    }
}
