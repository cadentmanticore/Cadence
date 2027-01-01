package com.cadentelite.cadence.algorithm

import com.cadentelite.cadence.model.Track
import kotlin.math.abs
import kotlin.random.Random

enum class QueueStyle(val label: String, val energyWeight: Double, val surprise: Double) {
    MATCH("Match the energy", 2.2, 0.25),
    BALANCED("Balanced", 1.2, 0.55),
    SURPRISE("Surprise me", 0.5, 1.1),
}

data class QueueRules(
    val style: QueueStyle = QueueStyle.BALANCED,
    /** 0 = mostly songs you know, 1 = mostly new ones. */
    val discovery: Double = 0.25,
    /** A song heard this recently is pushed far down. */
    val avoidRepeatMs: Long = 6 * 3_600_000L,
    val perArtist: Int = 3,
    val blockedArtists: Set<String> = emptySet(),
    val hideExplicit: Boolean = false,
)

/**
 * Turns a radio (plus songs from your own taste) into a queue that stays on the seed's mood without
 * being the same list every time.
 */
object QueueBuilder {
    private fun key(t: Track) = t.title.lowercase().substringBefore(" (").substringBefore(" [").trim() + "|" + artistsOf(t.artist).firstOrNull().orEmpty()

    fun build(
        seed: Track,
        radio: List<Track>,
        extra: List<Track>,
        taste: Taste,
        lastPlayed: Map<String, Long>,
        rules: QueueRules,
        now: Long,
        random: Random = Random(now),
        limit: Int = 40,
    ): List<Track> {
        val mood = Energy.of(seed.title, seed.album, seed.durationSec)
        val blocked = rules.blockedArtists.map { it.trim().lowercase() }.toSet()
        val seen = HashSet<String>().apply { add(key(seed)) }
        val pool = (radio.mapIndexed { i, t -> Triple(t, 1.6 - i.coerceAtMost(60) / 60.0, true) } +
            extra.mapIndexed { i, t -> Triple(t, 0.8 - i.coerceAtMost(60) / 120.0, false) })
            .filter { (t, _, _) ->
                t.id != seed.id && !(rules.hideExplicit && t.explicit) && artistsOf(t.artist).none { it in blocked } &&
                    t.id !in taste.skipped && seen.add(key(t))
            }

        val scored = pool.map { (t, prior, _) ->
            val energy = Energy.of(t.title, t.album, t.durationSec)
            val known = t.id in taste.known
            var score = prior + taste.affinity(t.artist) * 0.9
            score -= abs(energy - mood) * rules.style.energyWeight
            score += if (known) (1 - rules.discovery) * 0.4 else rules.discovery * 0.8
            val heard = lastPlayed[t.id]
            if (heard != null && now - heard < rules.avoidRepeatMs) score -= 3.0
            score += random.nextDouble() * rules.style.surprise
            Triple(t, score, energy)
        }.toMutableList()

        val out = ArrayList<Track>()
        val counts = HashMap<String, Int>()
        var energy = mood
        var previous = artistsOf(seed.artist).firstOrNull().orEmpty()
        while (out.size < limit && scored.isNotEmpty()) {
            var best = -1
            var bestScore = Double.NEGATIVE_INFINITY
            for ((i, candidate) in scored.withIndex()) {
                val artist = artistsOf(candidate.first.artist).firstOrNull().orEmpty()
                val used = counts[artist] ?: 0
                if (used >= rules.perArtist) continue
                // No sudden jumps from one song to the next, and no artist twice in a row.
                val value = candidate.second - abs(candidate.third - energy) * 0.8 - used * 0.3 - if (artist == previous) 0.9 else 0.0
                if (value > bestScore) {
                    best = i
                    bestScore = value
                }
            }
            if (best < 0) break
            val (track, _, trackEnergy) = scored.removeAt(best)
            previous = artistsOf(track.artist).firstOrNull().orEmpty()
            counts[previous] = (counts[previous] ?: 0) + 1
            energy = trackEnergy
            out += track
        }
        return out
    }
}
