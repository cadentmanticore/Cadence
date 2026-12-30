package com.cadentelite.cadence.yt

import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.io.InputStream
import java.io.SequenceInputStream
import java.util.Enumeration

/** Plays an unencrypted HLS playlist as one continuous file, which is how SoundCloud serves audio now. */
object Hls {
    fun isPlaylist(url: String) = url.substringBefore('?').endsWith(".m3u8") || "/playlist" in url && ".m3u8" in url

    private fun get(http: OkHttpClient, url: String, agent: String) =
        http.newCall(Request.Builder().url(url).header("User-Agent", agent).build()).execute().also {
            if (!it.isSuccessful) {
                it.close()
                throw IOException("Stream rejected (${it.code})")
            }
        }

    private fun segments(http: OkHttpClient, url: String, agent: String, depth: Int = 0): List<String> {
        val lines = get(http, url, agent).use { it.body!!.string() }.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val base = url.toHttpUrl()
        fun abs(path: String) = base.resolve(path)?.toString() ?: path
        if (lines.any { it.startsWith("#EXT-X-KEY") && "METHOD=NONE" !in it }) throw IOException("This track is protected and cannot be played")
        if (lines.any { it.startsWith("#EXT-X-STREAM-INF") }) {
            if (depth > 1) throw IOException("Playlist loop")
            return segments(http, abs(lines.first { !it.startsWith("#") }), agent, depth + 1)
        }
        val init = lines.firstOrNull { it.startsWith("#EXT-X-MAP") }?.substringAfter("URI=\"")?.substringBefore('"')
        return listOfNotNull(init?.let(::abs)) + lines.filter { !it.startsWith("#") }.map(::abs)
    }

    /** Segments are fetched one at a time, only as the player reaches them. */
    fun open(http: OkHttpClient, url: String, agent: String): InputStream {
        val parts = segments(http, url, agent)
        if (parts.isEmpty()) throw IOException("Empty playlist")
        val iterator = parts.iterator()
        return SequenceInputStream(object : Enumeration<InputStream> {
            override fun hasMoreElements() = iterator.hasNext()
            override fun nextElement(): InputStream = get(http, iterator.next(), agent).body!!.byteStream()
        })
    }
}
