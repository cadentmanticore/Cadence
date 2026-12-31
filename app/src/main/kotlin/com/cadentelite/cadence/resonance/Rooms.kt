package com.cadentelite.cadence.resonance

import com.cadentelite.cadence.Graph
import com.cadentelite.cadence.developer.DebugLog
import com.cadentelite.cadence.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.util.UUID
import kotlin.math.abs

data class ActiveRoom(val id: Int, val name: String, val state: RoomState = RoomState(), val driftMs: Long = 0, val problem: String? = null)

/**
 * Keeps this phone in step with a listening room. The host's player is the source of truth:
 * what they play, pause or seek is sent to the server, and everyone else follows it.
 */
class Rooms(private val graph: Graph) {
    private val mutable = MutableStateFlow<ActiveRoom?>(null)
    val current: StateFlow<ActiveRoom?> = mutable
    val active: Boolean get() = mutable.value != null

    private val clock = ServerClock()
    private var job: Job? = null
    private var appliedRev = -1
    private var settleUntil = 0L
    private var nudging = false
    private var loadedTrack: String? = null
    private var resyncs = 0 to ""

    fun join(id: Int, name: String) {
        if (mutable.value?.id == id) return
        leave()
        graph.lan.stop()
        mutable.value = ActiveRoom(id, name)
        appliedRev = -1
        loadedTrack = null
        useRoomSound(true)
        job = graph.scope.launch {
            var sincePoll = 4
            val live = Live(graph.api, id, "rooms/$id")
            launch { live.run() }
            while (isActive) {
                try {
                    if (live.changed() || ++sincePoll >= (if (live.connected) 20 else 4)) {
                        sincePoll = 0
                        val sent = System.currentTimeMillis()
                        val state = graph.api.get<RoomState>("rooms/$id")
                        clock.sample(sent, state.serverMs, System.currentTimeMillis())
                        accept(id, state)
                    }
                    follow()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    mutable.value = mutable.value?.copy(problem = e.message)
                    DebugLog.warn("E_SYNC", e.message.orEmpty())
                    if (e is ApiException && e.status in listOf(401, 403, 404, 423)) {
                        leave()
                        return@launch
                    }
                    // Back off while the connection is poor.
                    delay(3000)
                }
                delay(500)
            }
        }
    }

    private fun accept(id: Int, state: RoomState) {
        val now = mutable.value ?: return
        if (now.id != id || state.rev < now.state.rev) return
        mutable.value = now.copy(state = state, problem = null)
    }

    private fun serverNow() = System.currentTimeMillis() + clock.offset

    private suspend fun follow() {
        val room = mutable.value ?: return
        val state = room.state
        val track = state.track
        val player = graph.player
        val local = player.state.value
        val plus = graph.settings.value.plus
        val leads = state.isHost || state.everyoneControls
        val speed = state.audio["speed"] ?: 1f
        val expected = expectedPosition(state.positionMs, state.playing, state.updatedMs, serverNow())

        if (state.rev != appliedRev) {
            appliedRev = state.rev
            settleUntil = System.currentTimeMillis() + 2500
            if (track == null) return
            if (local.track?.id != track.id) {
                loadedTrack = track.id
                player.play(listOf(track))
                player.seekTo(expected)
            } else if (abs(player.position - expected) > plus.syncJumpMs) {
                player.seekTo(expected)
            }
            if (state.playing) player.resume() else player.pause()
            player.setSpeed(speed)
            return
        }
        if (track == null) {
            // An empty room starts with whatever the host is already playing.
            if (state.isHost && local.isPlaying && local.track != null) command("track", local.track, player.position)
            return
        }
        if (System.currentTimeMillis() < settleUntil || local.buffering) return
        val drift = expected - player.position
        mutable.value = room.copy(driftMs = drift)
        val mine = local.track
        if (leads && mine != null && mine.id != track.id) {
            // The host picked another song in the app: that becomes the room's song.
            loadedTrack = mine.id
            command("track", mine, player.position)
        } else if (leads && local.isPlaying != state.playing) {
            if (state.playing && loadedTrack == track.id && player.duration > 0 && player.position >= player.duration - 1500) command("next")
            else command(if (local.isPlaying) "play" else "pause")
        } else if (state.isHost && abs(drift) > 2500) {
            command("seek", positionMs = player.position)
        } else if (!state.isHost && state.playing) {
            if (mine?.id != track.id) {
                // Try to get back on the room's song, but give up if this phone refuses it (blocked or explicit).
                val tries = if (resyncs.second == track.id) resyncs.first else 0
                if (tries < 2) {
                    resyncs = tries + 1 to track.id
                    appliedRev = -1
                } else {
                    mutable.value = room.copy(problem = "This song can't play on your phone. It is blocked or unavailable.")
                }
                return
            }
            when (val fix = correct(expected, player.position, plus.syncToleranceMs, plus.syncJumpMs, speed)) {
                Correction.Keep -> if (nudging) {
                    nudging = false
                    player.setSpeed(speed)
                }
                is Correction.Nudge -> {
                    nudging = true
                    player.setSpeed(fix.speed)
                }
                is Correction.Jump -> {
                    player.seekTo(fix.toMs)
                    settleUntil = System.currentTimeMillis() + 2000
                }
            }
            if (!local.isPlaying) player.resume()
        }
    }

    suspend fun command(type: String, track: Track? = null, positionMs: Long? = null, itemId: Int? = null, audio: Map<String, Float>? = null) {
        val room = mutable.value ?: return
        val state = graph.api.request(
            RoomState.serializer(), "POST", "rooms/${room.id}",
            buildJsonObject {
                put("type", type)
                put("commandId", UUID.randomUUID().toString())
                if (track != null) putJsonObject("track") {
                    put("id", track.id); put("title", track.title); put("artist", track.artist); put("art", track.art); put("durationSec", track.durationSec)
                }
                if (positionMs != null) put("positionMs", positionMs)
                if (itemId != null) put("itemId", itemId)
                if (audio != null) putJsonObject("audio") { audio.forEach { (k, v) -> put(k, v) } }
            },
        )
        // Our own command is already true locally, so do not re-apply it to the player.
        if (type == "track" || type == "play" || type == "pause" || type == "seek") appliedRev = state.rev
        if (type == "track") loadedTrack = track?.id
        settleUntil = System.currentTimeMillis() + 1500
        accept(room.id, state)
    }

    fun leave() {
        val room = mutable.value ?: return
        job?.cancel()
        job = null
        mutable.value = null
        useRoomSound(false)
        graph.voice.leave()
        graph.player.setSpeed(graph.settings.value.speed)
        graph.scope.launch(Dispatchers.IO) { runCatching { graph.api.send("DELETE", "rooms/${room.id}") } }
    }

    /** Your own room sound: applied while inside a room, the everyday sound returns on leaving. */
    fun useRoomSound(entering: Boolean) {
        graph.settings.update { s ->
            val p = s.plus
            if (entering && p.roomSound && p.roomRestore.isEmpty()) {
                s.copy(stereoWidth = p.roomWidth, extra = s.extra.copy(vocalReduce = p.roomVocal)).copy(bassEnhance = p.roomBass)
                    .plus { copy(roomRestore = listOf(s.bassEnhance, s.vocalReduce, s.stereoWidth, p.warmth), warmth = p.roomWarmth) }
            } else if (!entering && p.roomRestore.size == 4) {
                s.copy(bassEnhance = p.roomRestore[0], stereoWidth = p.roomRestore[2], extra = s.extra.copy(vocalReduce = p.roomRestore[1]))
                    .plus { copy(warmth = p.roomRestore[3], roomRestore = emptyList()) }
            } else {
                s
            }
        }
    }
}
