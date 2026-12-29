package com.cadentelite.cadence.together

import android.content.Context
import android.net.Uri
import com.cadentelite.cadence.Graph
import com.cadentelite.cadence.data.PlaylistImport
import com.cadentelite.cadence.model.Track
import com.cadentelite.cadence.settings.CustomTheme
import com.cadentelite.cadence.settings.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/**
 * Builds and applies the things listeners can hand each other. Everything is rebuilt from a short
 * list of known fields, so keys, passwords and account data can never be included or overwritten.
 */
object Sharing {
    private const val LIMIT = 200
    private val json = Json { ignoreUnknownKeys = true }

    fun songs(title: String, tracks: List<Track>) = Share(
        "songs", title.take(60),
        tracks.filterNot { it.isLocal }.take(LIMIT).map { SharedSong(it.id, it.title.take(120), it.artist.take(80)) },
    )

    fun theme(theme: CustomTheme) =
        Share("theme", theme.name.take(40), data = mapOf("theme" to json.encodeToString(CustomTheme.serializer(), theme)))

    fun sound(s: Settings) = Share(
        "sound", "My sound settings",
        data = mapOf(
            "eqEnabled" to s.eqEnabled.toString(), "eqBands" to s.eqBands.joinToString(","), "eqPreset" to s.eqPreset,
            "stableVolume" to s.stableVolume.toString(), "clarity" to s.clarity.toString(), "bassEnhance" to s.bassEnhance.toString(),
            "stereoWidth" to s.stereoWidth.toString(), "crossfeed" to s.crossfeed.toString(), "spatial" to s.spatial.toString(),
        ),
    )

    fun stats(tracks: List<Track>) = songs("My most played", tracks.take(25))

    private fun applySound(s: Settings, d: Map<String, String>): Settings {
        fun f(key: String, old: Float, range: ClosedFloatingPointRange<Float>) = d[key]?.toFloatOrNull()?.coerceIn(range) ?: old
        return s.copy(
            eqEnabled = d["eqEnabled"]?.toBoolean() ?: s.eqEnabled,
            eqBands = d["eqBands"]?.split(',')?.mapNotNull { it.toIntOrNull()?.coerceIn(-1500, 1500) }?.take(16) ?: s.eqBands,
            eqPreset = d["eqPreset"]?.take(30) ?: s.eqPreset,
            stableVolume = d["stableVolume"]?.toBoolean() ?: s.stableVolume,
            clarity = f("clarity", s.clarity, 0f..1f), bassEnhance = f("bassEnhance", s.bassEnhance, 0f..1f),
            stereoWidth = f("stereoWidth", s.stereoWidth, 0f..2f), crossfeed = f("crossfeed", s.crossfeed, 0f..1f),
            spatial = d["spatial"]?.toBoolean() ?: s.spatial,
        )
    }

    /** Takes a received item into the library or settings and says what happened. */
    suspend fun accept(graph: Graph, share: Share): String {
        when (share.kind) {
            "songs" -> {
                val tracks = share.songs.take(LIMIT).filter { it.id.matches(Regex("[A-Za-z0-9_:\\-]{3,80}")) && Safety.isAllowed("${it.title} ${it.artist}") }
                    .map { Track(it.id, it.title, it.artist, art = if (':' in it.id) null else "https://i.ytimg.com/vi/${it.id}/mqdefault.jpg") }
                if (tracks.isEmpty()) return "Nothing to import"
                graph.library.createPlaylist(share.title.ifBlank { "Shared playlist" }, tracks)
                return "Saved ${tracks.size} songs as a playlist"
            }
            "names" -> {
                val found = share.songs.take(60).mapNotNull { wanted ->
                    runCatching { graph.music.search("${wanted.title} ${wanted.artist}", com.cadentelite.cadence.yt.SearchFilter.SONGS) }.getOrNull()
                        ?.shelves?.flatMap { it.items }?.filterIsInstance<com.cadentelite.cadence.model.SongItem>()?.firstOrNull()?.track
                }
                if (found.isEmpty()) return "No matches found"
                graph.library.createPlaylist(share.title, found)
                return "Matched ${found.size} songs into a playlist"
            }
            "theme" -> {
                val theme = runCatching { json.decodeFromString(CustomTheme.serializer(), share.data.getValue("theme")) }.getOrNull()
                    ?: return "That theme is damaged"
                graph.settings.update { it.copy(customThemes = it.customThemes.filterNot { t -> t.id == theme.id } + theme) }
                return "Theme added to your gallery"
            }
            "sound" -> {
                graph.settings.update { applySound(it, share.data) }
                return "Sound settings applied"
            }
        }
        return "Unknown item"
    }

    /** The system file picker path: only small text files that parse as a playlist or a Cadence share. */
    suspend fun fromFile(context: Context, uri: Uri): Share? = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)!!.use { input ->
                val buffer = ByteArray(300_001)
                var size = 0
                while (size < buffer.size) {
                    val read = input.read(buffer, size, buffer.size - size)
                    if (read < 0) break
                    size += read
                }
                require(size <= 300_000) { "Too large" }
                buffer.copyOf(size)
            }
            require(bytes.none { it == 0.toByte() }) { "Not a text file" }
            val text = String(bytes)
            if (text.trimStart().startsWith("{")) {
                json.decodeFromString(Share.serializer(), text)
            } else {
                // CSV and M3U name songs without ids, so they travel as titles the receiver can search.
                val wanted = PlaylistImport.parse(text).take(LIMIT)
                require(wanted.isNotEmpty())
                Share("names", "Song list", wanted.mapIndexed { i, w -> SharedSong("name$i", w.title.take(120), w.artist.take(80)) })
            }
        }.getOrNull()
    }
}
