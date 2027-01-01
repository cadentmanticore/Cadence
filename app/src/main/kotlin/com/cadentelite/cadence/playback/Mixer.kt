package com.cadentelite.cadence.playback

import com.cadentelite.cadence.Graph
import com.cadentelite.cadence.algorithm.Listen
import com.cadentelite.cadence.algorithm.QueueBuilder
import com.cadentelite.cadence.algorithm.QueueRules
import com.cadentelite.cadence.algorithm.Taste
import com.cadentelite.cadence.data.SongEntity
import com.cadentelite.cadence.model.Track
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first

fun SongEntity.asListen() = Listen(id, title, artist, durationSec, playCount, playedMs, lastPlayed, likedAt != null)

/** The queue behind a song: its radio, reshaped by your taste and your queue settings. */
object Mixer {
    suspend fun queueFor(graph: Graph, seed: Track, exclude: Set<String> = emptySet(), limit: Int = 40): List<Track> = coroutineScope {
        val settings = graph.settings.value
        val dao = graph.library.dao
        val recent = dao.recent(150).first()
        val history = (recent + dao.mostPlayed(80).first() + dao.liked().first()).distinctBy { it.id }
        val now = System.currentTimeMillis()
        val taste = Taste.from(history.map { it.asListen() }, now, settings.plus.interests)
        // A second radio from something you love by a different artist stops every queue looking the same.
        val other = history.filter { it.localUri == null && ':' !in it.id && it.id != seed.id && it.artist != seed.artist && it.id !in taste.skipped }
            .sortedByDescending { taste.affinity(it.artist) }.take(15).randomOrNull()
        val first = async { runCatching { graph.music.radio(seed.id) }.getOrDefault(emptyList()) }
        val second = async { other?.let { runCatching { graph.music.radio(it.id) }.getOrDefault(emptyList()).take(15) }.orEmpty() }
        val familiar = history.filter { it.localUri == null && ':' !in it.id && taste.affinity(it.artist) > 0.3 }.shuffled().take(12).map { it.toTrack() }
        val rules = QueueRules(
            style = settings.plus.queueStyle,
            discovery = settings.plus.discovery.toDouble(),
            avoidRepeatMs = settings.plus.avoidRepeatHours * 3_600_000L,
            perArtist = settings.plus.artistVariety.coerceAtLeast(1),
            blockedArtists = settings.blockedArtists.toSet(),
            hideExplicit = settings.hideExplicit,
        )
        QueueBuilder.build(
            seed, first.await().filter { it.id !in exclude }, (second.await() + familiar).filter { it.id !in exclude },
            taste, recent.associate { it.id to it.lastPlayed }, rules, now, limit = limit,
        )
    }
}
