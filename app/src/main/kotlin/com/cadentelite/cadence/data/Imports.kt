package com.cadentelite.cadence.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import com.cadentelite.cadence.Graph
import com.cadentelite.cadence.model.SongItem
import com.cadentelite.cadence.model.Track
import com.cadentelite.cadence.yt.SearchFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.zip.ZipInputStream

/** Brings playlists over from public links and from other players' backup files. */
object Imports {
    private const val BROWSER = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0 Safari/537.36"

    private operator fun JsonElement?.get(key: String): JsonElement? = (this as? JsonObject)?.get(key)
    private val JsonElement?.text: String get() = (this as? JsonPrimitive)?.content.orEmpty()
    private val JsonElement?.items: List<JsonElement> get() = (this as? JsonArray) ?: emptyList()

    private fun page(graph: Graph, url: String): String =
        graph.http.newCall(Request.Builder().url(url).header("User-Agent", BROWSER).build()).execute().use {
            if (!it.isSuccessful) throw IOException("The link answered ${it.code}")
            it.body?.string().orEmpty()
        }

    private fun script(html: String, id: String): JsonElement {
        val body = Regex("<script[^>]*id=\"$id\"[^>]*>(.*?)</script>", RegexOption.DOT_MATCHES_ALL).find(html)?.groupValues?.get(1)
            ?: throw IOException("This playlist can't be read. Is it public?")
        return Json.parseToJsonElement(body)
    }

    private suspend fun match(graph: Graph, wanted: List<Wanted>, progress: (String) -> Unit): List<Track> =
        wanted.take(500).mapIndexedNotNull { i, song ->
            progress("Matching ${i + 1} of ${wanted.size}…")
            runCatching {
                com.cadentelite.cadence.yt.Matcher.find(graph.music, Track("", song.title, song.artist), 0.35f)
            }.getOrNull()
        }

    /** Tidal, Qobuz, Amazon Music and others publish schema.org data on many public playlist pages. */
    private fun linkedData(html: String): List<Wanted> {
        val out = ArrayList<Wanted>()
        fun walk(e: JsonElement) {
            if (e is JsonObject) {
                if (e["@type"].text == "MusicRecording") {
                    val by = e["byArtist"]
                    out.add(Wanted(e["name"].text, if (by is JsonArray) by.items.firstOrNull()["name"].text else by["name"].text))
                }
                e.values.forEach(::walk)
            } else if (e is JsonArray) e.forEach(::walk)
        }
        Regex("<script[^>]*application/ld\\+json[^>]*>(.*?)</script>", RegexOption.DOT_MATCHES_ALL).findAll(html).forEach {
            runCatching { walk(Json.parseToJsonElement(it.groupValues[1])) }
        }
        return out.distinct()
    }

    /** Spotify, Apple Music, Deezer, YouTube and YouTube Music playlist links. Returns name and songs. */
    suspend fun fromLink(graph: Graph, link: String, progress: (String) -> Unit): Pair<String, List<Track>> = withContext(Dispatchers.IO) {
        val url = link.trim()
        when {
            "spotify.com" in url -> {
                val id = Regex("playlist/([A-Za-z0-9]+)").find(url)?.groupValues?.get(1) ?: throw IOException("Not a playlist link")
                val entity = script(page(graph, "https://open.spotify.com/embed/playlist/$id"), "__NEXT_DATA__")["props"]["pageProps"]["state"]["data"]["entity"]
                val wanted = entity["trackList"].items.map { Wanted(it["title"].text, it["subtitle"].text.substringBefore(',')) }
                entity["name"].text to match(graph, wanted, progress)
            }
            "deezer.com" in url -> {
                val id = Regex("playlist/(\\d+)").find(url)?.groupValues?.get(1) ?: throw IOException("Use the full deezer.com/playlist link")
                val root = Json.parseToJsonElement(page(graph, "https://api.deezer.com/playlist/$id"))
                val wanted = root["tracks"]["data"].items.map { Wanted(it["title"].text, it["artist"]["name"].text) }
                root["title"].text to match(graph, wanted, progress)
            }
            "music.apple.com" in url -> {
                val wanted = ArrayList<Wanted>()
                fun walk(e: JsonElement) {
                    if (e is JsonObject) {
                        if ("artistName" in e && "title" in e) wanted.add(Wanted(e["title"].text, e["artistName"].text))
                        e.values.forEach(::walk)
                    } else if (e is JsonArray) e.forEach(::walk)
                }
                walk(script(page(graph, url), "serialized-server-data"))
                "Apple Music import" to match(graph, wanted.distinct(), progress)
            }
            "youtube.com" in url || "youtu.be" in url -> {
                val id = Regex("[?&]list=([A-Za-z0-9_-]+)").find(url)?.groupValues?.get(1) ?: throw IOException("Not a playlist link")
                val found = graph.music.playlist(id)
                found.title.ifBlank { "YouTube import" } to found.tracks
            }
            else -> {
                val wanted = if (url.startsWith("https://")) linkedData(page(graph, url)) else emptyList()
                if (wanted.isEmpty()) throw IOException("That site doesn't publish its song list. Export a CSV or M3U file and import that.")
                "Imported playlist" to match(graph, wanted, progress)
            }
        }
    }

    /**
     * Reads the backups of ViMusic, Kreate, InnerTune, Metrolist style and SimpMusic apps, which are
     * SQLite databases (sometimes inside a zip). Liked songs and playlists are merged in.
     */
    suspend fun fromAppBackup(context: Context, graph: Graph, uri: Uri): String = withContext(Dispatchers.IO) {
        val copy = File(context.cacheDir, "import.db")
        context.contentResolver.openInputStream(uri)!!.buffered().use { input ->
            input.mark(4)
            val zipped = input.read() == 'P'.code && input.read() == 'K'.code
            input.reset()
            if (zipped) {
                val zip = ZipInputStream(input)
                var entry = zip.nextEntry
                while (entry != null && !(entry.name.endsWith(".db") || entry.name.contains("database", true))) entry = zip.nextEntry
                if (entry == null) throw IOException("No database inside that backup")
                copy.outputStream().use { zip.copyTo(it) }
            } else {
                copy.outputStream().use { input.copyTo(it) }
            }
        }
        val db = SQLiteDatabase.openDatabase(copy.path, null, SQLiteDatabase.OPEN_READWRITE)
        fun rows(sql: String, args: Array<String>? = null): List<Map<String, String>> = runCatching {
            db.rawQuery(sql, args).use { c ->
                buildList { while (c.moveToNext()) add((0 until c.columnCount).associate { c.getColumnName(it) to c.getString(it).orEmpty() }) }
            }
        }.getOrDefault(emptyList())

        fun track(row: Map<String, String>): Track? {
            val id = row["id"].orEmpty().ifBlank { row["videoId"].orEmpty() }
            if (id.isBlank() || id.startsWith("local:")) return null
            return Track(
                id = id,
                title = row["title"].orEmpty(),
                artist = row["artistsText"].orEmpty().ifBlank { row["artistName"].orEmpty().trim('[', ']').replace("\"", "") },
                art = row["thumbnailUrl"].orEmpty().ifBlank { row["thumbnails"].orEmpty() }.takeIf { it.startsWith("http") },
            )
        }

        try {
            val liked = listOf(
                "SELECT * FROM Song WHERE likedAt IS NOT NULL",
                "SELECT * FROM song WHERE liked = 1",
            ).firstNotNullOfOrNull { rows(it).takeIf { r -> r.isNotEmpty() } }.orEmpty().mapNotNull(::track)
            var likedCount = 0
            liked.forEach {
                graph.library.remember(it)
                if (graph.library.dao.song(it.id)?.likedAt == null) {
                    graph.library.dao.setLiked(it.id, System.currentTimeMillis())
                    likedCount++
                }
            }
            var playlists = 0
            val names = rows("SELECT id, name FROM Playlist").ifEmpty { rows("SELECT id, name FROM playlist") }
                .ifEmpty { rows("SELECT id, title AS name FROM local_playlist") }
            names.forEach { p ->
                val id = arrayOf(p["id"].orEmpty())
                val songs = listOf(
                    "SELECT s.* FROM SongPlaylistMap m JOIN Song s ON s.id = m.songId WHERE m.playlistId = ? ORDER BY m.position",
                    "SELECT s.* FROM playlist_song_map m JOIN song s ON s.id = m.songId WHERE m.playlistId = ? ORDER BY m.position",
                    "SELECT s.* FROM pair_song_local_playlist m JOIN song s ON s.videoId = m.songId WHERE m.playlistId = ? ORDER BY m.position",
                ).firstNotNullOfOrNull { rows(it, id).takeIf { r -> r.isNotEmpty() } }.orEmpty().mapNotNull(::track)
                if (songs.isNotEmpty()) {
                    graph.library.createPlaylist(p["name"].orEmpty(), songs.distinctBy { it.id })
                    playlists++
                }
            }
            if (likedCount == 0 && playlists == 0) "Nothing new found in that backup" else "Imported $likedCount likes and $playlists playlists"
        } finally {
            db.close()
            copy.delete()
        }
    }
}
