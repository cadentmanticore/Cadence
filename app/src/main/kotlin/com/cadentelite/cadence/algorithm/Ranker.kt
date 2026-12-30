package com.cadentelite.cadence.algorithm

data class Candidate(val id: String, val title: String, val artist: String, val source: Source, val rank: Int = 0)

/** Where a suggestion came from, with how much that alone says about fit. */
enum class Source(val prior: Double) { RELATED(0.55), LIBRARY(0.45), ACCOUNT(0.35), CHART(0.08) }

data class Tuning(
    /** 0 = only what you know, 1 = as much new music as possible. */
    val discovery: Double = 0.25,
    val perArtist: Int = 3,
    val matchLanguages: Boolean = true,
)

object Ranker {
    fun score(c: Candidate, taste: Taste, tuning: Tuning): Double? {
        if (c.id in taste.skipped) return null
        val affinity = taste.affinity(c.artist)
        val language = taste.scriptShare(c.title)
        if (!taste.isEmpty) {
            // Music in a script never listened to, by an artist never heard, is noise.
            if (tuning.matchLanguages && affinity == 0.0 && language < 0.05) return null
            // Charts are only welcome when they overlap with real taste.
            if (c.source == Source.CHART && affinity == 0.0 && tuning.discovery < 0.6) return null
        }
        val fresh = if (c.id in taste.known) 1.0 - tuning.discovery else 0.5 + tuning.discovery
        return c.source.prior + affinity * 1.6 + language * 0.3 + fresh * 0.5 - c.rank * 0.008
    }

    /** Best first, then spread so one artist cannot fill the screen. */
    fun rank(candidates: List<Candidate>, taste: Taste, tuning: Tuning, limit: Int): List<Candidate> {
        val scored = candidates.distinctBy { it.id }.mapNotNull { c -> score(c, taste, tuning)?.let { c to it } }.toMutableList()
        val seen = HashMap<String, Int>()
        val titles = HashSet<String>()
        val out = ArrayList<Candidate>()
        var previous = ""
        while (out.size < limit && scored.isNotEmpty()) {
            var best = -1
            var bestScore = Double.NEGATIVE_INFINITY
            for ((i, pair) in scored.withIndex()) {
                val artist = artistsOf(pair.first.artist).firstOrNull().orEmpty()
                val value = pair.second - (seen[artist] ?: 0) * 0.35 - if (artist == previous) 0.6 else 0.0
                if ((seen[artist] ?: 0) < tuning.perArtist && value > bestScore) {
                    best = i
                    bestScore = value
                }
            }
            if (best < 0) break
            val chosen = scored.removeAt(best).first
            // The same song uploaded twice should appear once.
            if (!titles.add(chosen.title.lowercase().substringBefore(" (").trim() + "|" + artistsOf(chosen.artist).firstOrNull())) continue
            previous = artistsOf(chosen.artist).firstOrNull().orEmpty()
            seen[previous] = (seen[previous] ?: 0) + 1
            out += chosen
        }
        return out
    }
}
