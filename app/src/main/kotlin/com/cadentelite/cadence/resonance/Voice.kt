package com.cadentelite.cadence.resonance

import com.cadentelite.cadence.Graph
import com.cadentelite.cadence.developer.DebugLog
import io.livekit.android.AudioOptions
import io.livekit.android.AudioType
import io.livekit.android.LiveKit
import io.livekit.android.LiveKitOverrides
import io.livekit.android.audio.NoAudioHandler
import io.livekit.android.events.RoomEvent
import io.livekit.android.events.collect
import io.livekit.android.room.Room
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Music turns down while somebody else is talking. The player reads this a few times a second. */
object VoiceDuck {
    @Volatile var gain = 1f
}

data class VoiceState(
    val roomId: Int = 0, val connecting: Boolean = false, val connected: Boolean = false,
    val canSpeak: Boolean = false, val muted: Boolean = true, val speaking: List<String> = emptyList(),
)

/**
 * Voice for rooms and stages over LiveKit, using a ticket from cadence-server.
 * It never takes audio focus, so the room's music keeps playing underneath.
 */
class Voice(private val graph: Graph) {
    private val mutable = MutableStateFlow(VoiceState())
    val state: StateFlow<VoiceState> = mutable

    private var room: Room? = null
    private var job: Job? = null

    fun join(roomId: Int) {
        leave()
        mutable.value = VoiceState(roomId, connecting = true)
        job = graph.scope.launch {
            try {
                val ticket = graph.api.post<VoiceTicket>("rooms/$roomId/voice")
                val live = LiveKit.create(
                    graph.context.applicationContext,
                    overrides = LiveKitOverrides(audioOptions = AudioOptions(audioHandler = NoAudioHandler(), audioOutputType = AudioType.MediaAudioType())),
                )
                room = live
                launch {
                    live.events.collect { event ->
                        when (event) {
                            is RoomEvent.ActiveSpeakersChanged -> {
                                val others = event.speakers.filter { it != live.localParticipant }
                                VoiceDuck.gain = if (others.isEmpty()) 1f else 0.35f
                                mutable.value = mutable.value.copy(speaking = event.speakers.mapNotNull { it.name?.ifBlank { null } ?: it.identity?.value })
                            }
                            is RoomEvent.Disconnected -> leave()
                            else -> Unit
                        }
                    }
                }
                live.connect(ticket.url, ticket.token)
                // Everyone joins muted; talking is always a deliberate tap.
                mutable.value = VoiceState(roomId, connected = true, canSpeak = ticket.canPublish)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                DebugLog.warn("E_VOICE", e.message.orEmpty())
                graph.context.let { android.widget.Toast.makeText(it, e.message ?: "Voice could not connect", android.widget.Toast.LENGTH_LONG).show() }
                leave()
            }
        }
    }

    fun setMuted(muted: Boolean) {
        val live = room ?: return
        if (!mutable.value.canSpeak) return
        graph.scope.launch {
            runCatching { live.localParticipant.setMicrophoneEnabled(!muted) }
                .onSuccess { mutable.value = mutable.value.copy(muted = muted) }
                .onFailure { DebugLog.warn("E_VOICE", it.message.orEmpty()) }
        }
    }

    fun leave() {
        val live = room
        room = null
        job?.cancel()
        job = null
        VoiceDuck.gain = 1f
        mutable.value = VoiceState()
        runCatching { live?.disconnect(); live?.release() }
    }
}
