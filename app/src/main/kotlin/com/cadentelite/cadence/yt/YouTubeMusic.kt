package com.cadentelite.cadence.yt

import com.cadentelite.cadence.model.Page
import com.cadentelite.cadence.model.Shelf
import com.cadentelite.cadence.model.SongItem
import com.cadentelite.cadence.model.Track
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

enum class SearchFilter(val label: String, val params: String?) {
    ALL("All", null),
    SONGS("Songs", "EgWKAQIIAWoKEAkQBRAKEAMQBA=="),
    VIDEOS("Videos", "EgWKAQIQAWoKEAkQChAFEAMQBA=="),
    ALBUMS("Albums", "EgWKAQIYAWoKEAkQChAFEAMQBA=="),
    ARTISTS("Artists", "EgWKAQIgAWoKEAkQChAFEAMQBA=="),
    PLAYLISTS("Playlists", "EgeKAQQoAEABagoQAxAEEAoQCRAF"),
}

data class Account(val name: String, val email: String, val avatar: String?, val handle: String = "")

class YouTubeMusic(val api: InnerTube) {

    private suspend fun browse(id: String, params: String? = null) = api.post("browse") {
        put("browseId", id)
        params?.let { put("params", it) }
    }

    private suspend fun continueBrowse(token: String) = api.post("browse") { put("continuation", token) }

    suspend fun home(params: String? = null): Page {
        val first = browse("FEmusic_home", params)
        var page = Parser.page(first)
        var token = first.findFirst("nextContinuationData")["continuation"].str
        val shelves = page.shelves.toMutableList()
        var rounds = 0
        while (token != null && rounds++ < 3) {
            val more = runCatching { continueBrowse(token!!) }.getOrNull() ?: break
            shelves += Parser.shelves(more)
            token = more.findFirst("nextContinuationData")["continuation"].str
        }
        page = page.copy(shelves = shelves)
        return page
    }

    suspend fun explore(): Page = Parser.page(browse("FEmusic_explore"))

    suspend fun browsePage(id: String, params: String?): Page = Parser.page(browse(id, params))

    suspend fun search(query: String, filter: SearchFilter): Page {
        val root = api.post("search") {
            put("query", query)
            filter.params?.let { put("params", it) }
        }
        return Page(shelves = Parser.shelves(root), continuation = Parser.continuation(root))
    }

    suspend fun searchMore(token: String): Page {
        val root = api.post("search") { put("continuation", token) }
        val items = root.findAll("musicResponsiveListItemRenderer").mapNotNull { Parser.listItem(it) }
        return Page(shelves = listOf(Shelf("", items)), continuation = Parser.continuation(root))
    }

    suspend fun suggestions(input: String): List<String> =
        api.post("music/get_search_suggestions") { put("input", input) }
            .findAll("searchSuggestionRenderer")
            .map { it["suggestion"].runsText }
            .filter { it.isNotBlank() }

    suspend fun artist(id: String): Page = Parser.page(browse(id))

    suspend fun album(id: String): Page {
        val root = browse(id)
        return Parser.fillFromHeader(Parser.page(root), id, root)
    }

    /** Loads a playlist and follows continuations, up to [limit] tracks. */
    suspend fun playlist(id: String, limit: Int = 1000): Page {
        val browseId = if (id.startsWith("VL")) id else "VL$id"
        val root = browse(browseId)
        val page = Parser.fillFromHeader(Parser.page(root), null, root)
        val main = root.findFirst("musicPlaylistShelfRenderer") ?: root.findFirst("musicShelfRenderer")
            ?: return page
        val tracks = Parser.shelves(wrap(main)).flatMap { it.items }.filterIsInstance<SongItem>()
            .map { it.track.copy(art = it.track.art ?: page.art) }.toMutableList()
        var token = Parser.continuation(main)
            ?: root.findFirst("secondaryContents")?.let { Parser.continuation(it) }
        var rounds = 0
        while (token != null && tracks.size < limit && rounds++ < 20) {
            val more = runCatching { continueBrowse(token!!) }.getOrNull() ?: break
            val batch = more.findAll("musicResponsiveListItemRenderer")
                .mapNotNull { (Parser.listItem(it) as? SongItem)?.track }
            if (batch.isEmpty()) break
            tracks += batch
            token = Parser.continuation(more)
        }
        return page.copy(tracks = tracks, continuation = null)
    }

    private fun wrap(shelf: kotlinx.serialization.json.JsonElement) =
        kotlinx.serialization.json.JsonObject(mapOf("musicShelfRenderer" to shelf))

    /** Endless "radio" for a song, the same queue the web app builds. */
    suspend fun radio(videoId: String): List<Track> {
        val root = api.post("next") {
            put("videoId", videoId)
            put("playlistId", "RDAMVM$videoId")
            put("isAudioOnly", true)
        }
        return root.findAll("playlistPanelVideoRenderer").mapNotNull(Parser::panelVideo)
    }

    private suspend fun watchTab(videoId: String, prefix: String): String? {
        val root = api.post("next") {
            put("videoId", videoId)
            put("isAudioOnly", true)
        }
        return root.findAll("tabRenderer")
            .mapNotNull { it.path("endpoint", "browseEndpoint", "browseId").str }
            .firstOrNull { it.startsWith(prefix) }
    }

    suspend fun lyrics(videoId: String): String? {
        val id = watchTab(videoId, "MPLY") ?: return null
        return browse(id).findFirst("musicDescriptionShelfRenderer")?.get("description")?.runsText?.takeIf { it.isNotBlank() }
    }

    suspend fun related(videoId: String): List<Shelf> {
        val id = watchTab(videoId, "MPTR") ?: return emptyList()
        return Parser.shelves(browse(id))
    }

    // ---- Signed in features ----

    suspend fun account(): Account? {
        val header = api.post("account/account_menu") {}.findFirst("activeAccountHeaderRenderer") ?: return null
        return Account(
            name = header["accountName"].runsText,
            email = header["email"].runsText.ifBlank { header["channelHandle"].runsText },
            avatar = header["accountPhoto"].findFirst("thumbnails").list.lastOrNull()["url"].str,
            handle = header["channelHandle"].runsText,
        )
    }

    suspend fun libraryPlaylists(): Page = Parser.page(browse("FEmusic_liked_playlists"))
    suspend fun libraryAlbums(): Page = Parser.page(browse("FEmusic_liked_albums"))
    suspend fun libraryArtists(): Page = Parser.page(browse("FEmusic_library_corpus_track_artists"))
    suspend fun likedSongs(): List<Track> = playlist("LM", limit = 3000).tracks

    suspend fun setLiked(videoId: String, liked: Boolean) {
        api.post(if (liked) "like/like" else "like/removelike") {
            putJsonObject("target") { put("videoId", videoId) }
        }
    }
}
