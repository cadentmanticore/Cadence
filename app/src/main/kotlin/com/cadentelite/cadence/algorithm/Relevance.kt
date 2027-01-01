package com.cadentelite.cadence.algorithm

import com.cadentelite.cadence.model.Track

/** Keeps search results that answer the question and drops bait: ringtones, hour loops, reactions and the like. */
object Relevance {
    private val junk = listOf(
        "ringtone", "whatsapp status", "status video", "1 hour", "10 hours", "1hour", "hour loop", "type beat", "reaction",
        "tutorial", "lesson", "how to play", "karaoke", "teaser", "trailer", "#shorts", "full movie", "jukebox", "nonstop",
        "non stop", "8d audio", "cover by", "caller tune", "gameplay",
    )

    private fun words(text: String) = text.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }

    fun isJunk(title: String, query: String): Boolean {
        val t = title.lowercase()
        val q = query.lowercase()
        // Someone who types "karaoke" wants karaoke.
        return junk.any { it in t && it !in q }
    }

    /** Share of the typed words found in the title or artist; the last word may still be half typed. */
    fun match(track: Track, query: String): Float {
        val wanted = words(query)
        if (wanted.isEmpty()) return 1f
        val have = words("${track.title} ${track.artist} ${track.album.orEmpty()}")
        return wanted.count { w -> have.any { it == w || (w.length >= 3 && it.startsWith(w)) } }.toFloat() / wanted.size
    }

    /** Never returns an empty list for a non-empty one: a weak answer still beats none. */
    fun clean(tracks: List<Track>, query: String): List<Track> {
        val kept = tracks.filter { !isJunk(it.title, query) && match(it, query) >= 0.5f }
        val list = kept.ifEmpty { tracks.filter { !isJunk(it.title, query) }.ifEmpty { tracks } }
        // One copy of each song, and results with a real artist name first among equals.
        return list.distinctBy { words(it.title.substringBefore(" (")).joinToString(" ") + "|" + words(it.artist).firstOrNull() }
            .sortedBy { if (it.artist.isBlank() || it.artist.equals("unknown", true)) 1 else 0 }
    }
}
