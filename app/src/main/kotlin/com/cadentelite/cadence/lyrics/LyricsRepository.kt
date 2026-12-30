package com.cadentelite.cadence.lyrics

import android.icu.text.Transliterator
import android.os.Build
import com.cadentelite.cadence.model.Track
import com.cadentelite.cadence.settings.LyricsSource
import com.cadentelite.cadence.settings.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/** [synced] is in [LyricsFormat] storage form. */
data class FoundLyrics(val synced: String?, val plain: String?, val source: String) {
    val wordSynced: Boolean get() = synced?.contains('<') == true
}

private operator fun JsonElement?.get(key: String): JsonElement? = (this as? JsonObject)?.get(key)
private val JsonElement?.text: String? get() = (this as? JsonPrimitive)?.contentOrNull
private val JsonElement?.long: Long? get() = text?.toDoubleOrNull()?.toLong()
private val JsonElement?.items: List<JsonElement> get() = (this as? JsonArray) ?: emptyList()

class LyricsRepository(
    client: OkHttpClient,
    private val youtube: suspend (String) -> String?,
) {
    private val http = client.newBuilder().callTimeout(9, TimeUnit.SECONDS).build()
    private val json = Json { ignoreUnknownKeys = true }
    private val ai = Ai(client)
    private val noise = Regex("""\s*[(\[](official|lyric|audio|video|visuali[sz]er|remaster|feat\.?|ft\.?|with)[^)\]]*[)\]]""", RegexOption.IGNORE_CASE)

    fun clean(title: String): String = title.replace(noise, "").trim()

    /**
     * Asks providers in the user's order. A word synced answer wins immediately (when word by word
     * is on); otherwise the first line synced answer is kept while a few more are tried.
     */
    suspend fun find(track: Track, settings: Settings): FoundLyrics? {
        musixmatchKey = settings.musixmatchKey
        var lineSynced: FoundLyrics? = null
        var plain: FoundLyrics? = null
        var triedAfterHit = 0
        for (source in settings.lyricsSources) {
            val found = fetch(source, track) ?: continue
            when {
                found.wordSynced -> return found
                found.synced != null && lineSynced == null -> lineSynced = found
                plain == null -> plain = found
            }
            if (lineSynced != null && (!settings.wordByWord || ++triedAfterHit > 3)) break
        }
        return lineSynced ?: plain
    }

    suspend fun fetch(source: LyricsSource, track: Track): FoundLyrics? = withTimeoutOrNull(10_000) {
        withContext(Dispatchers.IO) {
            runCatching { query(source, track) }.getOrNull()
        }
    }

    private fun get(url: String, params: Map<String, String> = emptyMap(), headers: Map<String, String> = emptyMap()): String? {
        val built = url.toHttpUrl().newBuilder()
        params.forEach { (k, v) -> if (v.isNotBlank()) built.addQueryParameter(k, v) }
        val request = Request.Builder().url(built.build()).header("User-Agent", "Cadence/5.00 (Android music player)")
            .apply { headers.forEach { (k, v) -> header(k, v) } }.build()
        return http.newCall(request).execute().use { if (it.isSuccessful) it.body?.string() else null }
    }

    private fun parseJson(body: String?): JsonElement? = body?.let { runCatching { json.parseToJsonElement(it) }.getOrNull() }

    /** Deezer's lyrics with a short lived anonymous session. Returns nothing if Deezer declines. */
    private fun deezerLyrics(title: String, artist: String, seconds: Int): FoundLyrics? {
        val hit = parseJson(get("https://api.deezer.com/search", mapOf("q" to "$artist $title", "limit" to "5")))["data"].items
            .firstOrNull { seconds == 0 || abs((it["duration"].long ?: 0) - seconds) <= 5 } ?: return null
        val id = hit["id"].text ?: return null
        val jwt = parseJson(get("https://auth.deezer.com/login/anonymous", mapOf("jo" to "p", "rto" to "c", "i" to "c")))["jwt"].text ?: return null
        val query = buildJsonObject {
            put("query", "query(\$id: String!) { track(trackId: \$id) { lyrics { text synchronizedLines { milliseconds line } } } }")
            put("variables", buildJsonObject { put("id", id) })
        }.toString()
        val request = Request.Builder().url("https://pipe.deezer.com/api").header("Authorization", "Bearer $jwt")
            .post(query.toRequestBody("application/json".toMediaType())).build()
        val body = http.newCall(request).execute().use { if (it.isSuccessful) it.body?.string() else null }
        val lyrics = parseJson(body)["data"]["track"]["lyrics"]
        val lines = lyrics["synchronizedLines"].items.mapNotNull { l ->
            Line(l["milliseconds"].long ?: return@mapNotNull null, l["line"].text.orEmpty(), emptyList(), 0)
        }
        if (lines.isNotEmpty()) return FoundLyrics(LyricsFormat.write(lines), null, LyricsSource.DEEZER.label)
        return lyrics["text"].text?.takeIf { it.isNotBlank() }?.let { FoundLyrics(null, it, LyricsSource.DEEZER.label) }
    }

    /** Set from settings before a search. */
    @Volatile var musixmatchKey = ""

    /** Recognises TTML, LRC or plain text. */
    fun convert(body: String?, source: LyricsSource): FoundLyrics? {
        val text = body?.trim().orEmpty()
        if (text.isEmpty()) return null
        if (text.startsWith("<?xml") || text.startsWith("<tt")) {
            val lines = LyricsFormat.ttml(text)
            return if (lines.isEmpty()) null else FoundLyrics(LyricsFormat.write(lines), null, source.label)
        }
        val lines = LyricsFormat.parse(text)
        if (lines.isNotEmpty()) return FoundLyrics(LyricsFormat.write(lines), null, source.label)
        return if (text.startsWith("{") || text.startsWith("<")) null else FoundLyrics(null, text, source.label)
    }

    private suspend fun query(source: LyricsSource, track: Track): FoundLyrics? {
        val title = clean(track.title)
        val artist = track.artist.substringBefore(" • ").substringBefore(",").trim()
        val duration = if (track.durationSec > 0) track.durationSec.toString() else ""
        val videoId = track.id.takeIf { !track.isLocal && ':' !in it }.orEmpty()
        fun fits(seconds: Long?) = track.durationSec == 0 || seconds == null || abs(seconds - track.durationSec) <= 5
        fun out(lines: List<Line>) = if (lines.isEmpty()) null else FoundLyrics(LyricsFormat.write(lines), null, source.label)

        return when (source) {
            LyricsSource.MUSIXMATCH -> {
                if (musixmatchKey.isBlank()) return null
                val base = mapOf("q_track" to title, "q_artist" to artist, "apikey" to musixmatchKey)
                val synced = parseJson(get("https://api.musixmatch.com/ws/1.1/matcher.subtitle.get", base))["message"]["body"]["subtitle"]["subtitle_body"].text
                val body = synced ?: parseJson(get("https://api.musixmatch.com/ws/1.1/matcher.lyrics.get", base))["message"]["body"]["lyrics"]["lyrics_body"].text
                convert(body, source)
            }
            LyricsSource.DEEZER -> deezerLyrics(title, artist, track.durationSec)
            LyricsSource.BETTERLYRICS -> convert(
                parseJson(get("https://lyrics-api.boidu.dev/getLyrics", mapOf("s" to title, "a" to artist, "d" to duration)))["ttml"].text,
                source,
            )
            LyricsSource.LIMUSIC -> {
                if (videoId.isEmpty()) return null
                val root = parseJson(get("https://lyrics.limusic.app/v1/lyrics/$videoId"))
                out(
                    root["lines"].items.mapNotNull { l ->
                        val start = l["time_ms"].long ?: return@mapNotNull null
                        val words = l["words"].items.mapNotNull { w ->
                            Word(w["start_ms"].long ?: return@mapNotNull null, w["end_ms"].long ?: return@mapNotNull null, w["text"].text.orEmpty())
                        }
                        Line(start, l["text"].text.orEmpty(), spaced(words, l["text"].text.orEmpty()), l["end_time_ms"].long ?: 0)
                    },
                )
            }
            LyricsSource.QQMUSIC -> {
                val referer = mapOf("Referer" to "https://y.qq.com/")
                val search = parseJson(
                    get("https://c.y.qq.com/splcloud/fcgi-bin/smartbox_new.fcg", mapOf("key" to "$title $artist", "format" to "json"), referer),
                )
                val hits = search["data"]["song"]["itemlist"].items
                // This search has no durations, so insist on a matching title and artist.
                val mid = hits.firstOrNull {
                    it["name"].text.orEmpty().contains(title, true) && it["singer"].text.orEmpty().contains(artist, true)
                }?.get("mid")?.text ?: return null
                val body = parseJson(
                    get("https://c.y.qq.com/lyric/fcgi-bin/fcg_query_lyric_new.fcg", mapOf("songmid" to mid, "format" to "json", "nobase64" to "1"), referer),
                )
                convert(body["lyric"].text, source)
            }
            LyricsSource.LRCRED -> {
                val root = parseJson(get("https://lrc.red/api/v1", mapOf("q" to "$title $artist")))
                val hit = root["results"].items.firstOrNull { fits(it["duration"].long) } ?: return null
                val link = hit["lyricsUrl"].text ?: return null
                convert(get(if (link.startsWith("/")) "https://lrc.red$link" else link), source)
            }
            LyricsSource.LRCLIB -> {
                val root = parseJson(get("https://lrclib.net/api/search", mapOf("track_name" to title, "artist_name" to artist)))
                val hits = root.items.filter { fits(it["duration"].long) }
                val best = hits.firstOrNull { !it["syncedLyrics"].text.isNullOrBlank() } ?: hits.firstOrNull() ?: return null
                convert(best["syncedLyrics"].text?.takeIf(String::isNotBlank) ?: best["plainLyrics"].text, source)
            }
            LyricsSource.LYRICSPLUS, LyricsSource.BINIMUM -> {
                val params = mapOf("title" to title, "artist" to artist, "duration" to duration)
                val hosts = if (source == LyricsSource.BINIMUM) listOf("lyricsplus.binimum.org")
                else listOf("lyricsplus.atomix.one", "lyricsplus.prjktla.workers.dev", "lyricsplus.prjktla.my.id")
                val root = hosts.firstNotNullOfOrNull { host ->
                    runCatching { parseJson(get("https://$host/v2/lyrics/get", params)) }.getOrNull()?.takeIf { it["lyrics"].items.isNotEmpty() }
                } ?: return null
                out(
                    root["lyrics"].items.mapNotNull { l ->
                        val start = l["time"].long ?: return@mapNotNull null
                        val words = l["syllabus"].items.mapNotNull { w ->
                            val at = w["time"].long ?: return@mapNotNull null
                            Word(at, at + (w["duration"].long ?: 300), w["text"].text.orEmpty())
                        }
                        Line(start, l["text"].text.orEmpty(), words, start + (l["duration"].long ?: 0))
                    },
                )
            }
            LyricsSource.APPLE -> {
                // Apple's public catalogue search gives the song id, Paxsenix returns its timed lyrics.
                val found = parseJson(get("https://itunes.apple.com/search", mapOf("term" to "$title $artist", "entity" to "song", "limit" to "5", "country" to "US")))
                val id = found["results"].items.firstOrNull { fits(it["trackTimeMillis"].long?.div(1000)) }?.get("trackId").text ?: return null
                val root = parseJson(get("https://lyrics.paxsenix.org/apple-music/lyrics", mapOf("id" to id)))
                out(
                    root["content"].items.mapNotNull { l ->
                        val start = l["timestamp"].long ?: return@mapNotNull null
                        var line = ""
                        val words = l["text"].items.mapNotNull { w ->
                            val word = w["text"].text.orEmpty() + if (w["part"].text == "true") "" else " "
                            line += word
                            Word(w["timestamp"].long ?: return@mapNotNull null, w["endtime"].long ?: return@mapNotNull null, word)
                        }
                        Line(start, line.trim(), words, l["endtime"].long ?: 0)
                    },
                )
            }
            LyricsSource.NETEASE -> {
                val found = parseJson(get("https://music.163.com/api/search/get", mapOf("s" to "$title $artist", "type" to "1", "limit" to "5")))
                val id = found["result"]["songs"].items.firstOrNull { fits(it["duration"].long?.div(1000)) }?.get("id").text ?: return null
                val root = parseJson(get("https://music.163.com/api/song/lyric", mapOf("id" to id, "lv" to "1")))
                convert(root["lrc"]["lyric"].text, source)
            }
            LyricsSource.LYRICSOVH -> {
                val url = "https://api.lyrics.ovh/v1".toHttpUrl().newBuilder().addPathSegment(artist.ifBlank { "-" }).addPathSegment(title).build()
                parseJson(get(url.toString()))["lyrics"].text?.takeIf(String::isNotBlank)?.let { FoundLyrics(null, it.trim(), source.label) }
            }
            LyricsSource.UNISON -> {
                val root = parseJson(
                    get("https://unison.boidu.dev/lyrics", mapOf("song" to title, "artist" to artist, "duration" to duration, "v" to videoId)),
                )
                val data = root["data"] ?: root
                convert(data["lyrics"].text ?: data["ttml"].text, source)
            }
            LyricsSource.SIMPMUSIC -> {
                if (videoId.isEmpty()) return null
                val root = parseJson(get("https://api-lyrics.simpmusic.org/v1/$videoId"))
                val hit = root["data"].items.firstOrNull { fits(it["durationSeconds"].long) } ?: return null
                convert(hit["richSyncLyrics"].text?.takeIf(String::isNotBlank) ?: hit["syncedLyrics"].text?.takeIf(String::isNotBlank) ?: hit["plainLyric"].text, source)
            }
            LyricsSource.KUGOU -> {
                val search = parseJson(
                    get(
                        "https://lyrics.kugou.com/search",
                        mapOf("ver" to "1", "man" to "yes", "client" to "pc", "keyword" to "$artist - $title", "duration" to if (track.durationSec > 0) "${track.durationSec * 1000L}" else ""),
                    ),
                )
                val hit = search["candidates"].items.firstOrNull { fits(it["duration"].long?.div(1000)) } ?: return null
                val file = parseJson(
                    get(
                        "https://lyrics.kugou.com/download",
                        mapOf("fmt" to "lrc", "charset" to "utf8", "client" to "pc", "ver" to "1", "id" to hit["id"].text.orEmpty(), "accesskey" to hit["accesskey"].text.orEmpty()),
                    ),
                )
                val encoded = file["content"].text ?: return null
                convert(String(java.util.Base64.getMimeDecoder().decode(encoded)).removePrefix("\uFEFF"), source)
            }
            LyricsSource.YOUTUBE -> if (videoId.isEmpty()) null else youtube(videoId)?.let { FoundLyrics(null, it, source.label) }
        }
    }

    /** Some word lists carry no spaces: borrow them from the full line. */
    private fun spaced(words: List<Word>, line: String): List<Word> {
        var cursor = 0
        return words.map { word ->
            val bare = word.text.trim()
            val at = line.indexOf(bare, cursor)
            if (at < 0) return@map word
            cursor = at + bare.length
            if (cursor < line.length && line[cursor] == ' ') word.copy(text = "$bare ") else word.copy(text = bare)
        }
    }

    /** Latin spelling of non Latin scripts, done on the device. */
    fun romanize(text: String): String? {
        if (Build.VERSION.SDK_INT < 29 || text.none { it.isLetter() && it.code > 0x24F }) return null
        return Transliterator.getInstance("Any-Latin; Latin-ASCII").transliterate(text)
    }

    /** Translates lines with the user's AI endpoint if set up, otherwise a free web translator. */
    suspend fun translate(lines: List<String>, settings: Settings): List<String>? = withContext(Dispatchers.IO) {
        runCatching {
            val joined = lines.joinToString("\n") { it.ifBlank { "-" } }
            val result = if (ai.configured(settings)) {
                ai.translate(joined, settings)
            } else {
                val url = "https://translate.googleapis.com/translate_a/single"
                val root = parseJson(get(url, mapOf("client" to "gtx", "sl" to "auto", "tl" to settings.translateTo, "dt" to "t", "q" to joined)))
                (root as? JsonArray)?.firstOrNull().items.joinToString("") { it.items.firstOrNull().text.orEmpty() }
            }
            result?.trim()?.split('\n')?.takeIf { it.size >= lines.size / 2 }
        }.getOrNull()
    }
}
