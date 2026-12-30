package com.cadentelite.cadence.playback

import android.content.ComponentName
import android.content.Context
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.cadentelite.cadence.Graph
import com.cadentelite.cadence.model.Track
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class PlayerState(
    val track: Track? = null,
    val isPlaying: Boolean = false,
    val buffering: Boolean = false,
    val queue: List<Track> = emptyList(),
    val index: Int = 0,
    val shuffle: Boolean = false,
    val repeat: Int = Player.REPEAT_MODE_OFF,
    val error: String? = null,
)

/** The app's handle on the playback service. Calls made before it connects are queued. */
class PlayerConnection(private val context: Context, private val graph: Graph) {
    private var controller: MediaController? = null
    private var connecting = false
    private val pending = mutableListOf<(MediaController) -> Unit>()
    private val mutableState = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = mutableState

    fun connect() {
        if (controller != null || connecting) return
        connecting = true
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token)
            .setListener(object : MediaController.Listener {
                override fun onDisconnected(controller: MediaController) {
                    this@PlayerConnection.controller = null
                    mutableState.value = PlayerState()
                }
            })
            .buildAsync()
        future.addListener({
            connecting = false
            val c = runCatching { future.get() }.getOrNull() ?: return@addListener
            controller = c
            c.addListener(object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) =
                    publish(c, events.contains(Player.EVENT_TIMELINE_CHANGED))
                override fun onPlayerError(error: PlaybackException) {
                    mutableState.value = mutableState.value.copy(error = "Playback problem. Retrying…")
                }
            })
            publish(c)
            pending.forEach { it(c) }
            pending.clear()
        }, ContextCompat.getMainExecutor(context))
    }

    /** The queue is only rebuilt when it changes: decoding hundreds of items on every event stutters. */
    private fun publish(c: MediaController, queueChanged: Boolean = true) {
        val queue = if (queueChanged || mutableState.value.queue.size != c.mediaItemCount) {
            (0 until c.mediaItemCount).mapNotNull { c.getMediaItemAt(it).toTrack() }
        } else {
            mutableState.value.queue
        }
        mutableState.value = PlayerState(
            track = c.currentMediaItem?.toTrack(),
            isPlaying = c.isPlaying,
            buffering = c.playbackState == Player.STATE_BUFFERING && c.playWhenReady,
            queue = queue,
            index = c.currentMediaItemIndex,
            shuffle = c.shuffleModeEnabled,
            repeat = c.repeatMode,
        )
    }

    private fun withController(action: (MediaController) -> Unit) {
        controller?.let(action) ?: run {
            pending += action
            connect()
        }
    }

    /** Replaces the playing song with another version of it (audio or music video). */
    fun swapCurrent(track: Track) {
        val c = controller ?: return
        val index = c.currentMediaItemIndex
        if (c.mediaItemCount == 0) return
        val playing = c.playWhenReady
        c.replaceMediaItem(index, track.toMediaItem())
        c.seekTo(index, 0)
        c.playWhenReady = playing
        c.prepare()
    }

    val position: Long get() = controller?.currentPosition?.coerceAtLeast(0) ?: 0
    val duration: Long
        get() = controller?.duration?.takeIf { it > 0 } ?: (state.value.track?.durationSec?.times(1000L) ?: 0)

    private fun visible(tracks: List<Track>): List<Track> =
        graph.settings.value.let { s -> tracks.filterNot { (s.hideExplicit && it.explicit) || it.artist in s.blockedArtists } }

    fun play(tracks: List<Track>, start: Int = 0, shuffle: Boolean = false) {
        val chosen = tracks.getOrNull(start)
        val list = visible(tracks)
        if (list.isEmpty()) {
            Toast.makeText(context, "Nothing to play", Toast.LENGTH_SHORT).show()
            return
        }
        val index = if (shuffle) list.indices.random() else list.indexOfFirst { it.id == chosen?.id }.coerceAtLeast(0)
        // Keep very long lists light: a window of 500 songs around the chosen one.
        val from = (index - 100).coerceAtLeast(0)
        val window = list.subList(from, minOf(list.size, from + 500))
        withController {
            it.shuffleModeEnabled = shuffle
            it.setMediaItems(window.map { t -> t.toMediaItem() }, index - from, 0)
            it.prepare()
            it.play()
        }
    }

    /** Plays one song and builds an endless queue of similar music behind it. */
    fun playRadio(track: Track) {
        play(listOf(track))
        if (track.isLocal) return
        graph.scope.launch {
            val more = runCatching { graph.music.radio(track.id) }.getOrDefault(emptyList())
            val rest = visible(more).filter { it.id != track.id }.take(40)
            val c = controller ?: return@launch
            if (c.currentMediaItem?.mediaId == track.id) {
                // Drop anything added meanwhile so there are no duplicates.
                if (c.mediaItemCount > 1) c.removeMediaItems(1, c.mediaItemCount)
                c.addMediaItems(rest.map { it.toMediaItem() })
            }
        }
    }

    fun playNext(track: Track) = withController {
        if (it.mediaItemCount == 0) play(listOf(track)) else it.addMediaItem(it.currentMediaItemIndex + 1, track.toMediaItem())
    }

    fun addToQueue(tracks: List<Track>) = withController {
        if (it.mediaItemCount == 0) play(tracks) else it.addMediaItems(tracks.map { t -> t.toMediaItem() })
    }

    fun toggle() = withController {
        if (it.isPlaying) {
            it.pause()
        } else {
            if (it.playbackState == Player.STATE_IDLE) it.prepare()
            if (it.playbackState == Player.STATE_ENDED) it.seekTo(0, 0)
            it.play()
        }
    }

    /** Sets play or pause outright, which is safe while a song is still loading. */
    fun setPlaying(playing: Boolean) = withController {
        if (playing && it.playbackState == Player.STATE_IDLE) it.prepare()
        it.playWhenReady = playing
    }

    /** Stops everything and empties the queue, which also removes the notification. */
    fun dismiss() = withController {
        it.sendCustomCommand(androidx.media3.session.SessionCommand(CMD_DISMISS, android.os.Bundle.EMPTY), android.os.Bundle.EMPTY)
    }

    private var nudged = 1f

    /** Tiny speed change used to stay in step with a listening room. */
    fun nudge(factor: Float) {
        if (factor == nudged) return
        nudged = factor
        withController { it.setPlaybackSpeed(graph.settings.value.speed * factor) }
    }

    fun next() = withController { it.seekToNext() }
    fun pause() = withController { it.pause() }
    fun resume() = withController {
        if (it.playbackState == Player.STATE_IDLE) it.prepare()
        it.play()
    }
    fun retry() = withController {
        it.prepare()
        it.play()
    }
    /** Temporary tempo change for room sync; pitch is kept. */
    fun setSpeed(speed: Float) = withController { it.setPlaybackSpeed(speed) }
    fun previous() = withController { it.seekToPrevious() }
    fun seekTo(ms: Long) = withController { it.seekTo(ms.coerceAtLeast(0)) }
    fun seekBy(ms: Long) = withController { it.seekTo((it.currentPosition + ms).coerceAtLeast(0)) }
    fun skipTo(index: Int) = withController {
        it.seekTo(index, 0)
        it.prepare()
        it.play()
    }
    fun move(from: Int, to: Int) = withController { it.moveMediaItem(from, to) }
    fun remove(index: Int) = withController { it.removeMediaItem(index) }
    fun clearUpcoming() = withController {
        if (it.mediaItemCount > it.currentMediaItemIndex + 1) it.removeMediaItems(it.currentMediaItemIndex + 1, it.mediaItemCount)
    }
    fun toggleShuffle() = withController { it.shuffleModeEnabled = !it.shuffleModeEnabled }
    fun cycleRepeat() = withController { it.repeatMode = (it.repeatMode + 2) % 3 }

    /** Temporary speed boost used while the artwork is held. */
    fun holdSpeed(active: Boolean) = withController {
        val s = graph.settings.value
        it.setPlaybackSpeed(if (active) (s.speed * 2f).coerceAtMost(3f) else s.speed)
    }
}
