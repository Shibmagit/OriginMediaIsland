package io.github.shibmagit.originmediaisland.service

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import io.github.shibmagit.originmediaisland.OriginMediaIslandApp

/**
 * Quick Settings / Control Center tile to pause or resume Origin Media Island in 1 tap.
 */
class BridgeToggleTileService : TileService() {

    private val engine: BridgeEngine
        get() = (application as OriginMediaIslandApp).bridgeEngine

    override fun onStartListening() {
        super.onStartListening()
        engine.refreshPermissionsAndSettings()
        syncTile()
    }

    override fun onClick() {
        super.onClick()
        val current = engine.uiState.value.bridgeEnabled
        engine.setBridgeEnabled(!current)
        syncTile()
    }

    private fun syncTile() {
        val tile = qsTile ?: return
        val state = engine.uiState.value
        when {
            !state.listenerPermissionGranted -> {
                tile.state = Tile.STATE_UNAVAILABLE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "Needs setup"
                }
            }
            state.bridgeEnabled -> {
                tile.state = Tile.STATE_ACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = if (state.mirroredMedia != null) {
                        state.mirroredMedia.sourceAppLabel
                    } else {
                        "Ready"
                    }
                }
            }
            else -> {
                tile.state = Tile.STATE_INACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "Paused"
                }
            }
        }
        tile.label = "Media Island"
        runCatching { tile.updateTile() }
    }
}
