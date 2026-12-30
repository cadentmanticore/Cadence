package com.cadentelite.cadence.yt

import com.cadentelite.cadence.model.SongItem
import com.cadentelite.cadence.model.Track
import java.net.URLDecoder
import java.net.URLEncoder
import java.text.Normalizer
import kotlin.math.abs

/** Scores search results so catalogue songs turn into the right recording, not merely the first hit. */
object Matcher {
    private const val PREFIX = "mx:"
    private val variants = listOf("remix", "live", "cover", "karaoke", "instrumental", "slowed", "sped up", "reverb", "8d", "nightcore", "acoustic", "mashup", "lofi", "lo-fi")
    private val decoration = Regex("""\s*[(\[](official|lyric|audio|video|visuali[sz]er|remaster|feat\.?|ft\.?|with|from)[^)\]]*[)\]]""", RegexOption.IGNORE_CASE)

    fun normalize(text: String): String = Normalizer.normalize(text.replace(decoration, ""), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

    private fun tokens(text: String) = normalize(text).split(' ').filter { it.isNotBlank() }.toSet()

    private fun overlap(a: Set<String>, b: Set<String>): Float =
        if (a.isEmpty() || b.isEmpty()) 0f else a.intersect(b).size.toFloat() / a.union(b).size

    /** 0 is unrelated, about 1 is certainly the same recording. */
    fun score(wanted: Track, candidate: Track): Float {
        val title = overlap(tokens(wanted.title), tokens(candidate.title))
        val a = tokens(wanted.artist)
        val b = tokens(candidate.artist)
        val artist = if (a.isEmpty()) 0.5f else a.intersect(b).size.toFloat() / minOf(a.size, b.size.coerceAtLeast(1))
        var total = title * 0.55f + artist.coerceAtMost(1f) * 0.3f
        if (wanted.durationSec > 0 && candidate.durationSec > 0) {
            val off = abs(wanted.durationSec - candidate.durationSec)
            total += when {
                off <= 2 -> 0.2f
                off <= 6 -> 0.12f
                off <= 15 -> 0.02f
                else -> -0.15f
            }
        }
        val w = wanted.title.lowercase()
        val c = candidate.title.lowercase()
        total -= variants.count { (it in c) != (it in w) } * 0.2f
        if (normalize(wanted.title) == normalize(candidate.title)) total += 0.1f
        return total
    }

    /** Orders provider results by how well they answer what was typed. */
    fun rank(query: String, tracks: List<Track>): List<Track> {
        val words = tokens(query)
        if (words.isEmpty()) return tracks
        return tracks.withIndex().sortedByDescending { (index, t) ->
            val hay = tokens("${t.title} ${t.artist}")
            val hit = words.count { it in hay }.toFloat() / words.size
            val extra = variants.count { it in t.title.lowercase() && it !in query.lowercase() }
            hit * 2f + overlap(words, hay) - extra * 0.4f - index * 0.01f
        }.map { it.value }
    }

    /** A queueable song known only by name; the audio is found the moment it is played. */
    fun lazy(title: String, artist: String, durationSec: Int = 0, art: String? = null, album: String? = null): Track {
        fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
        return Track(
            id = "$PREFIX${enc(title)}~${enc(artist)}~$durationSec",
            title = title, artist = artist, art = art, album = album, durationSec = durationSec,
        )
    }

    fun handles(id: String) = id.startsWith(PREFIX)

    fun decode(id: String): Track? {
        val parts = id.removePrefix(PREFIX).split('~')
        if (parts.size < 3) return null
        fun dec(s: String) = URLDecoder.decode(s, "UTF-8")
        return Track(id, dec(parts[0]), dec(parts[1]), durationSec = parts[2].toIntOrNull() ?: 0)
    }

    suspend fun find(music: YouTubeMusic, wanted: Track, strictness: Float = 0.45f): Track? {
        val query = "${wanted.title} ${wanted.artist.substringBefore(",")}".trim()
        suspend fun best(filter: SearchFilter) = music.search(query, filter).shelves
            .flatMap { it.items }.filterIsInstance<SongItem>().map { it.track }
            .take(10).map { it to score(wanted, it) }.maxByOrNull { it.second }
        val song = best(SearchFilter.SONGS)
        if (song != null && song.second >= 0.7f) return song.first
        val video = runCatching { best(SearchFilter.VIDEOS) }.getOrNull()
        return listOfNotNull(song, video).maxByOrNull { it.second }?.takeIf { it.second >= strictness }?.first
    }
}
