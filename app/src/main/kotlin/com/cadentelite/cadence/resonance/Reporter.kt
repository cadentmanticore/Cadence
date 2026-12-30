package com.cadentelite.cadence.resonance

import com.cadentelite.cadence.Graph
import kotlinx.coroutines.delay
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/** Once a minute of real listening is reported for presence and the leaderboard, only if allowed. */
suspend fun reportListening(graph: Graph) {
    var seconds = 0
    var last: String? = null
    while (true) {
        delay(5000)
        val state = graph.player.state.value
        if (state.isPlaying) seconds += 5
        val s = graph.settings.value
        if (seconds < 60 || !s.plus.countMyListening || !graph.api.signedIn) continue
        val track = state.track
        val fresh = track != null && track.id != last
        runCatching {
            graph.api.send("POST", "listening") {
                put("seconds", seconds)
                put("newTrack", fresh)
                if (track != null && !track.isLocal && s.resonanceShareActivity) putJsonObject("track") {
                    put("id", track.id); put("title", track.title); put("artist", track.artist); put("art", track.art); put("durationSec", track.durationSec)
                }
            }
        }
        last = track?.id
        seconds = 0
    }
}
