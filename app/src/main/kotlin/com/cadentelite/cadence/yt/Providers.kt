package com.cadentelite.cadence.yt

import android.net.Uri
import com.cadentelite.cadence.model.Track
import com.cadentelite.cadence.settings.MusicSource
import com.cadentelite.cadence.settings.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * Extra music sources. Track ids carry a prefix ("js:", "au:", "ia:", "rad:", "sub:") so queue,
 * likes, history and playlists treat them like any other song.
 */
class Providers(private val http: OkHttpClient, private val settings: () -> Settings) {
    private val agent = "Cadence/5.00 (Android music player)"
    private val prefixes = listOf("js:", "au:", "ia:", "rad:", "sub:")

    private val rotation = Rotation(listOf(MusicSource.JIOSAAVN, MusicSource.AUDIUS, MusicSource.SOUNDCLOUD, MusicSource.BANDCAMP))

    fun handles(id: String) = prefixes.any { id.startsWith(it) }

    private fun get(url: String, params: List<Pair<String, String>> = emptyList()): JsonElement {
        val built = url.toHttpUrl().newBuilder()
        params.forEach { (k, v) -> built.addQueryParameter(k, v) }
        val request = Request.Builder().url(built.build()).header("User-Agent", agent).build()
        return http.newCall(request).execute().use {
            if (!it.isSuccessful) throw IOException("Server answered ${it.code}")
            Json.parseToJsonElement(it.body?.string().orEmpty())
        }
    }

    suspend fun search(source: MusicSource, query: String): List<Track> {
        val line = if (settings().plus.rotateSources) rotation.line(source) else listOf(source)
        var failure: Exception? = null
        for (next in line) {
            try {
                return searchOne(next, query)
            } catch (e: Exception) {
                if (!isRateLimit(e)) throw e
                rotation.rest(next)
                failure = e
            }
        }
        throw failure ?: IOException("No source is available")
    }

    private suspend fun searchOne(source: MusicSource, query: String): List<Track> = withContext(Dispatchers.IO) {
        val found = when (source) {
            MusicSource.JIOSAAVN -> saavn(query)
            MusicSource.AUDIUS -> audius(query)
            MusicSource.ARCHIVE -> archive(query)
            MusicSource.RADIO -> radio(query)
            MusicSource.SUBSONIC -> subsonic(query)
            MusicSource.DEEZER, MusicSource.APPLE, MusicSource.SPOTIFY, MusicSource.QQ, MusicSource.KUGOU ->
                com.cadentelite.cadence.discover.Catalog(http, settings).search(source, query)
            else -> OtherSources.search(source, query)
        }
        if (source == MusicSource.RADIO || source == MusicSource.ARCHIVE) found
        else com.cadentelite.cadence.algorithm.Relevance.clean(Matcher.rank(query, found), query)
    }

    suspend fun stream(id: String, high: Boolean): AudioStream = withContext(Dispatchers.IO) {
        val url = when {
            id.startsWith("js:") -> saavnUrl(id.removePrefix("js:"), high)
            id.startsWith("au:") -> "https://api.audius.co/v1/tracks/${id.removePrefix("au:")}/stream?app_name=Cadence"
            id.startsWith("ia:") -> {
                val item = id.removePrefix("ia:")
                "https://archive.org/download".toHttpUrl().newBuilder().addPathSegment(item.substringBefore('/'))
                    .addPathSegments(item.substringAfter('/')).build().toString()
            }
            id.startsWith("rad:") -> id.removePrefix("rad:")
            else -> subsonicUrl("stream", listOf("id" to id.removePrefix("sub:")) + if (high) listOf("format" to "raw") else listOf("maxBitRate" to "128"))
        }
        AudioStream(url, agent, 0, "audio/mpeg", null, System.currentTimeMillis() + 3_000_000)
    }

    // ---- JioSaavn (AAC up to 320 kbps) ----

    private val saavnApi = "https://www.jiosaavn.com/api.php"
    private fun saavnParams(call: String, vararg extra: Pair<String, String>) =
        listOf("__call" to call, "_format" to "json", "_marker" to "0", "api_version" to "4", "ctx" to "web6dot0") + extra

    private fun html(s: String?) = s.orEmpty().replace("&quot;", "\"").replace("&amp;", "&").replace("&#039;", "'")

    private fun saavn(query: String): List<Track> =
        get(saavnApi, saavnParams("search.getResults", "q" to query, "n" to "30", "p" to "1"))["results"].list.mapNotNull {
            Track(
                id = "js:" + (it["id"].str ?: return@mapNotNull null),
                title = html(it["title"].str),
                artist = html(it["subtitle"].str).substringBefore(" - "),
                album = html(it.path("more_info", "album").str),
                art = it["image"].str?.replace("150x150", "500x500"),
                durationSec = it.path("more_info", "duration").str?.toIntOrNull() ?: 0,
                explicit = it["explicit_content"].str == "1",
            )
        }

    private fun saavnUrl(id: String, high: Boolean): String {
        val song = get(saavnApi, saavnParams("song.getDetails", "pids" to id))["songs"][0]
        val locked = song.path("more_info", "encrypted_media_url").str ?: throw IOException("JioSaavn has no stream for this song")
        val cipher = Cipher.getInstance("DES/ECB/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec("38346591".toByteArray(), "DES"))
        val url = String(cipher.doFinal(java.util.Base64.getDecoder().decode(locked)))
        val rate = when {
            !high -> "_96"
            song.path("more_info", "320kbps").str == "true" -> "_320"
            else -> "_160"
        }
        return url.replace("_96", rate).replace("http://", "https://")
    }

    // ---- Audius (open, artist uploaded) ----

    private fun audius(query: String): List<Track> =
        get("https://api.audius.co/v1/tracks/search", listOf("query" to query, "app_name" to "Cadence"))["data"].list.mapNotNull {
            Track(
                id = "au:" + (it["id"].str ?: return@mapNotNull null),
                title = it["title"].str.orEmpty(),
                artist = it.path("user", "name").str.orEmpty(),
                art = it.path("artwork", "480x480").str,
                durationSec = it["duration"].num?.toInt() ?: 0,
            )
        }

    // ---- Internet Archive (free lossless concerts and releases) ----

    private suspend fun archive(query: String): List<Track> = coroutineScope {
        val safe = query.replace(Regex("[^\\p{L}\\p{N} ]"), " ").trim()
        val docs = get(
            "https://archive.org/advancedsearch.php",
            listOf("q" to "($safe) AND mediatype:audio AND format:Flac", "fl[]" to "identifier", "fl[]" to "title", "fl[]" to "creator", "rows" to "6", "sort[]" to "downloads desc", "output" to "json"),
        ).path("response", "docs").list
        docs.map { doc ->
            async(Dispatchers.IO) {
                val item = doc["identifier"].str ?: return@async emptyList<Track>()
                runCatching {
                    val meta = get("https://archive.org/metadata/$item")
                    val files = meta["files"].list
                    val audio = files.filter { it["name"].str?.endsWith(".flac", true) == true }
                        .ifEmpty { files.filter { it["name"].str?.endsWith(".mp3", true) == true } }
                    audio.take(12).map { f ->
                        val name = f["name"].str.orEmpty()
                        val length = f["length"].str.orEmpty()
                        Track(
                            id = "ia:$item/$name",
                            title = f["title"].str ?: name.substringAfterLast('/').substringBeforeLast('.'),
                            artist = f["artist"].str ?: meta.path("metadata", "creator").str ?: "Internet Archive",
                            album = meta.path("metadata", "title").str,
                            art = "https://archive.org/services/img/$item",
                            durationSec = if (':' in length) length.split(':').fold(0) { a, b -> a * 60 + (b.toIntOrNull() ?: 0) } else length.toDoubleOrNull()?.toInt() ?: 0,
                        )
                    }
                }.getOrDefault(emptyList())
            }
        }.awaitAll().flatten()
    }

    // ---- Live radio (radio-browser.info) ----

    private fun radio(query: String): List<Track> = get(
        "https://de1.api.radio-browser.info/json/stations/search",
        listOf("name" to query, "limit" to "50", "hidebroken" to "true", "order" to "votes", "reverse" to "true"),
    ).list.filter { it["hls"].num != 1.0 }.mapNotNull {
        Track(
            id = "rad:" + (it["url_resolved"].str?.takeIf(String::isNotBlank) ?: return@mapNotNull null),
            title = it["name"].str.orEmpty().trim(),
            artist = listOfNotNull("Live radio", it["country"].str?.takeIf(String::isNotBlank)).joinToString(" • "),
            art = it["favicon"].str?.takeIf { f -> f.startsWith("http") },
        )
    }

    // ---- Your own Subsonic / Navidrome server (original lossless files) ----

    private fun subsonicUrl(method: String, params: List<Pair<String, String>>): String {
        val s = settings()
        if (s.subsonicUrl.isBlank()) throw IOException("Add your server in Settings › Music sources")
        val salt = System.nanoTime().toString(36)
        val token = MessageDigest.getInstance("MD5").digest((s.subsonicPassword + salt).toByteArray()).joinToString("") { "%02x".format(it) }
        val built = (s.subsonicUrl.trimEnd('/') + "/rest/$method").toHttpUrl().newBuilder()
        (listOf("u" to s.subsonicUser, "t" to token, "s" to salt, "v" to "1.16.1", "c" to "Cadence", "f" to "json") + params)
            .forEach { (k, v) -> built.addQueryParameter(k, v) }
        return built.build().toString()
    }

    private fun subsonic(query: String): List<Track> {
        val root = get(subsonicUrl("search3", listOf("query" to query, "songCount" to "50")))["subsonic-response"]
        if (root["status"].str != "ok") throw IOException(root.path("error", "message").str ?: "Server refused the request")
        return root.path("searchResult3", "song").list.mapNotNull {
            Track(
                id = "sub:" + (it["id"].str ?: return@mapNotNull null),
                title = it["title"].str.orEmpty(),
                artist = it["artist"].str.orEmpty(),
                album = it["album"].str,
                art = it["coverArt"].str?.let { c -> subsonicUrl("getCoverArt", listOf("id" to c, "size" to "600")) }?.let { u -> Uri.parse(u).toString() },
                durationSec = it["duration"].num?.toInt() ?: 0,
            )
        }
    }
}
