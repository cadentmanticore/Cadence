package com.cadentelite.cadence.yt

import com.cadentelite.cadence.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import kotlin.math.abs

private fun OkHttpClient.getJson(url: String): JsonElement? {
    val request = Request.Builder().url(url).header("User-Agent", "Cadence/5.00 (Android music player)").build()
    return newCall(request).execute().use { r ->
        if (!r.isSuccessful) null else Json.parseToJsonElement(r.body?.string().orEmpty())
    }
}

data class LyricLine(val timeMs: Long, val text: String)

data class LrcResult(val synced: String?, val plain: String?, val title: String, val artist: String, val durationSec: Int)

/** Free community lyrics from lrclib.net. No key needed. */
class LrcLib(private val http: OkHttpClient) {
    private val noise = Regex("""\s*[(\[][^)\]]*(official|video|audio|lyric|visuali[sz]er|remaster)[^)\]]*[)\]]""", RegexOption.IGNORE_CASE)

    fun clean(title: String): String = title.replace(noise, "").trim()

    suspend fun search(title: String, artist: String): List<LrcResult> = withContext(Dispatchers.IO) {
        val url = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
            .addQueryParameter("track_name", clean(title))
            .apply { if (artist.isNotBlank()) addQueryParameter("artist_name", artist.substringBefore(",").trim()) }
            .build().toString()
        http.getJson(url).list.map {
            LrcResult(
                synced = it["syncedLyrics"].str?.takeIf(String::isNotBlank),
                plain = it["plainLyrics"].str?.takeIf(String::isNotBlank),
                title = it["trackName"].str.orEmpty(),
                artist = it["artistName"].str.orEmpty(),
                durationSec = it["duration"].num?.toInt() ?: 0,
            )
        }.filter { it.synced != null || it.plain != null }
    }

    suspend fun best(track: Track): LrcResult? {
        val results = search(track.title, track.artist)
        fun close(r: LrcResult) = track.durationSec == 0 || abs(r.durationSec - track.durationSec) <= 4
        return results.firstOrNull { it.synced != null && close(it) }
            ?: results.firstOrNull { close(it) }
    }

    companion object {
        private val stamp = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")

        fun parse(lrc: String): List<LyricLine> = lrc.lineSequence().flatMap { raw ->
            val stamps = stamp.findAll(raw).toList()
            val text = raw.replace(stamp, "").trim()
            stamps.asSequence().map { m ->
                val (min, sec, frac) = m.destructured
                val ms = if (frac.isEmpty()) 0L else frac.padEnd(3, '0').toLong()
                LyricLine(min.toLong() * 60_000 + sec.toLong() * 1000 + ms, text)
            }
        }.sortedBy { it.timeMs }.toList()
    }
}

data class SkipSegment(val startMs: Long, val endMs: Long, val category: String)

/** sponsor.ajay.app: community marked non-music parts of videos. */
class SponsorBlock(private val http: OkHttpClient) {
    suspend fun segments(videoId: String, categories: List<String>): List<SkipSegment> = withContext(Dispatchers.IO) {
        if (categories.isEmpty()) return@withContext emptyList()
        val url = "https://sponsor.ajay.app/api/skipSegments".toHttpUrl().newBuilder()
            .addQueryParameter("videoID", videoId)
            .addQueryParameter("categories", categories.joinToString(",", "[", "]") { "\"$it\"" })
            .build().toString()
        http.getJson(url).list.mapNotNull {
            val start = it["segment"][0].num ?: return@mapNotNull null
            val end = it["segment"][1].num ?: return@mapNotNull null
            SkipSegment((start * 1000).toLong(), (end * 1000).toLong(), it["category"].str.orEmpty())
        }
    }
}
