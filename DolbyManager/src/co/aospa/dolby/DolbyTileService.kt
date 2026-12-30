/*
 * Copyright (C) 2023-24 Paranoid Android
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package co.aospa.dolby

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

class DolbyTileService : TileService() {

    private val dolbyController by lazy { DolbyController.getInstance(applicationContext) }

    override fun onStartListening() {
        dolbyController.syncActiveDevice()
        qsTile.apply {
            state = if (dolbyController.dsOn) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            subtitle = dolbyController.getProfileName() ?: getString(R.string.dolby_unknown)
            updateTile()
        }
        super.onStartListening()
    }

    override fun onClick() {
        dolbyController.syncActiveDevice()
        val isDsOn = dolbyController.dsOn
        dolbyController.setDsOnAndPersist(!isDsOn) // toggle
        qsTile.apply {
            state = if (isDsOn) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
            subtitle = dolbyController.getProfileName() ?: getString(R.string.dolby_unknown)
            updateTile()
        }
        super.onClick()
    }
}
