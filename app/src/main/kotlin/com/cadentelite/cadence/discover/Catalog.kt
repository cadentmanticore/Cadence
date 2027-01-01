package com.cadentelite.cadence.discover

import com.cadentelite.cadence.model.Track
import com.cadentelite.cadence.settings.ChartSource
import com.cadentelite.cadence.settings.MusicSource
import com.cadentelite.cadence.settings.Settings
import com.cadentelite.cadence.yt.Matcher
import com.cadentelite.cadence.yt.get
import com.cadentelite.cadence.yt.list
import com.cadentelite.cadence.yt.num
import com.cadentelite.cadence.yt.path
import com.cadentelite.cadence.yt.str
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import okhttp3.Credentials
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

data class Release(val title: String, val artist: String, val art: String?)

/**
 * Public catalogues used for search, charts and new releases. They name songs; the audio is
 * matched on YouTube Music at play time ([Matcher.lazy]).
 */
class Catalog(client: OkHttpClient, private val settings: () -> Settings) {
    private val http = client.newBuilder().callTimeout(12, TimeUnit.SECONDS).build()
    private var spotifyToken = ""
    private var spotifyExpires = 0L

    private fun read(request: Request): JsonElement = http.newCall(request).execute().use {
        if (!it.isSuccessful) throw IOException("Server answered ${it.code}")
        Json.parseToJsonElement(it.body?.string().orEmpty())
    }

    private fun fetch(url: String, vararg params: Pair<String, String>, headers: Map<String, String> = emptyMap()): JsonElement {
        val built = url.toHttpUrl().newBuilder()
        params.forEach { (k, v) -> built.addQueryParameter(k, v) }
        val request = Request.Builder().url(built.build()).header("User-Agent", "Cadence/7.0 (Android music player)")
        headers.forEach { (k, v) -> request.header(k, v) }
        return read(request.build())
    }

    private fun country() = settings().region.ifBlank { Locale.getDefault().country }.ifBlank { "US" }

    suspend fun search(source: MusicSource, query: String): List<Track> = withContext(Dispatchers.IO) {
        when (source) {
            MusicSource.DEEZER -> fetch("https://api.deezer.com/search", "q" to query, "limit" to "40")["data"].list.mapNotNull(::deezer)
            MusicSource.APPLE -> fetch("https://itunes.apple.com/search", "term" to query, "entity" to "song", "limit" to "40", "country" to country())["results"].list.mapNotNull {
                Matcher.lazy(
                    it["trackName"].str ?: return@mapNotNull null, it["artistName"].str.orEmpty(),
                    ((it["trackTimeMillis"].num ?: 0.0) / 1000).toInt(),
                    it["artworkUrl100"].str?.replace("100x100", "600x600"), it["collectionName"].str,
                )
            }
            MusicSource.SPOTIFY -> spotify(query)
            MusicSource.QQ -> fetch(
                "https://c.y.qq.com/splcloud/fcgi-bin/smartbox_new.fcg", "key" to query, "format" to "json",
                headers = mapOf("Referer" to "https://y.qq.com/"),
            ).path("data", "song", "itemlist").list.mapNotNull {
                Matcher.lazy(it["name"].str ?: return@mapNotNull null, it["singer"].str.orEmpty())
            }
            MusicSource.KUGOU -> fetch("https://mobilecdn.kugou.com/api/v3/search/song", "format" to "json", "keyword" to query, "page" to "1", "pagesize" to "30")
                .path("data", "info").list.mapNotNull {
                    Matcher.lazy(it["songname"].str ?: return@mapNotNull null, it["singername"].str.orEmpty(), it["duration"].num?.toInt() ?: 0, album = it["album_name"].str)
                }
            else -> emptyList()
        }
    }

    private fun deezer(it: JsonElement): Track? {
        val title = it["title"].str ?: return null
        return Matcher.lazy(
            title, it.path("artist", "name").str.orEmpty(), it["duration"].num?.toInt() ?: 0,
            it.path("album", "cover_xl").str ?: it.path("album", "cover_big").str, it.path("album", "title").str,
        )
    }

    private fun spotify(query: String): List<Track> {
        val s = settings()
        if (s.spotifyClientId.isBlank() || s.spotifyClientSecret.isBlank()) {
            throw IOException("Add your Spotify client id and secret in Settings › Music sources")
        }
        if (System.currentTimeMillis() > spotifyExpires) {
            val answer = read(
                Request.Builder().url("https://accounts.spotify.com/api/token")
                    .header("Authorization", Credentials.basic(s.spotifyClientId, s.spotifyClientSecret))
                    .post(FormBody.Builder().add("grant_type", "client_credentials").build()).build(),
            )
            spotifyToken = answer["access_token"].str ?: throw IOException("Spotify refused those credentials")
            spotifyExpires = System.currentTimeMillis() + 3_000_000
        }
        return fetch("https://api.spotify.com/v1/search", "q" to query, "type" to "track", "limit" to "10", headers = mapOf("Authorization" to "Bearer $spotifyToken"))
            .path("tracks", "items").list.mapNotNull {
                Matcher.lazy(
                    it["name"].str ?: return@mapNotNull null, it["artists"].list.joinToString(", ") { a -> a["name"].str.orEmpty() },
                    ((it["duration_ms"].num ?: 0.0) / 1000).toInt(), it.path("album", "images").list.firstOrNull()?.get("url").str,
                    it.path("album", "name").str,
                )
            }
    }

    suspend fun charts(source: ChartSource, count: Int): List<Track> = withContext(Dispatchers.IO) {
        when (source) {
            ChartSource.DEEZER -> fetch("https://api.deezer.com/chart/0/tracks", "limit" to "$count")["data"].list.mapNotNull(::deezer)
            ChartSource.APPLE -> fetch("https://rss.marketingtools.apple.com/api/v2/${country().lowercase()}/music/most-played/$count/songs.json")
                .path("feed", "results").list.mapNotNull {
                    Matcher.lazy(it["name"].str ?: return@mapNotNull null, it["artistName"].str.orEmpty(), art = it["artworkUrl100"].str?.replace("100x100", "600x600"))
                }
        }
    }

    /** The newest records by the artists you play, most recent first. */
    suspend fun releasesBy(artists: List<String>): List<Release> = withContext(Dispatchers.IO) {
        val since = java.time.LocalDate.now().minusYears(2).toString()
        artists.take(8).flatMap { artist ->
            runCatching {
                fetch("https://itunes.apple.com/search", "term" to artist, "entity" to "album", "attribute" to "artistTerm", "limit" to "25", "country" to country())["results"].list
                    .mapNotNull {
                        val by = it["artistName"].str.orEmpty()
                        val date = it["releaseDate"].str.orEmpty()
                        // The catalogue matches loosely, so the artist name is checked again here.
                        if (!by.contains(artist, ignoreCase = true) || date < since) null
                        else date to Release(it["collectionName"].str ?: return@mapNotNull null, by, it["artworkUrl100"].str?.replace("100x100", "600x600"))
                    }
                    .sortedByDescending { r -> r.first }.take(3)
            }.getOrDefault(emptyList())
        }.sortedByDescending { it.first }.map { it.second }.distinctBy { it.title.lowercase() }.take(20)
    }

    suspend fun releases(): List<Release> = withContext(Dispatchers.IO) {
        fetch("https://rss.marketingtools.apple.com/api/v2/${country().lowercase()}/music/most-played/20/albums.json")
            .path("feed", "results").list.mapNotNull {
                Release(it["name"].str ?: return@mapNotNull null, it["artistName"].str.orEmpty(), it["artworkUrl100"].str?.replace("100x100", "600x600"))
            }
    }
}
