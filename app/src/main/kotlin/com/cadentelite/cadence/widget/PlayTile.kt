package com.cadentelite.cadence.widget

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.cadentelite.cadence.graph
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Quick Settings tile to play or pause from the notification shade. */
class PlayTile : TileService() {
    private var watching: Job? = null

    override fun onStartListening() {
        val player = graph.player
        player.connect()
        watching = graph.scope.launch {
            player.state.collect { state ->
                qsTile?.apply {
                    this.state = if (state.isPlaying) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
                    label = if (state.isPlaying) "Pause Cadence" else "Play Cadence"
                    updateTile()
                }
            }
        }
    }

    override fun onStopListening() {
        watching?.cancel()
    }

    override fun onClick() {
        graph.player.toggle()
    }
}
