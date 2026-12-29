package com.cadentelite.cadence.yt

import com.cadentelite.cadence.model.AlbumItem
import com.cadentelite.cadence.model.ArtistItem
import com.cadentelite.cadence.model.Chip
import com.cadentelite.cadence.model.Item
import com.cadentelite.cadence.model.Page
import com.cadentelite.cadence.model.PlaylistItem
import com.cadentelite.cadence.model.Shelf
import com.cadentelite.cadence.model.SongItem
import com.cadentelite.cadence.model.Track
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * Turns InnerTube renderer trees into Cadence models. It searches for renderers by name instead of
 * following fixed paths, so layout reshuffles on the server rarely break it.
 */
object Parser {
    private val durationRegex = Regex("""^(\d{1,2}:)?\d{1,2}:\d{2}$""")
    private val sizeRegex = Regex("""=w\d+-h\d+.*$|=s\d+.*$""")
    private val typeWords = setOf("Song", "Video", "Album", "Single", "EP", "Artist", "Playlist", "Episode")

    fun upscale(url: String?, size: Int = 544): String? {
        if (url == null) return null
        return if ("googleusercontent.com" in url || "ggpht.com" in url) {
            sizeRegex.replace(url, "=w$size-h$size-l90-rj")
        } else if ("i.ytimg.com/vi/" in url && ("hqdefault" in url || "sddefault" in url)) {
            // Those two are letterboxed with black bars; the 16:9 variant crops cleanly.
            url.substringBefore('?').replace("hqdefault", "mqdefault").replace("sddefault", "mqdefault")
        } else {
            url
        }
    }

    private fun thumbnail(node: JsonElement?): String? =
        upscale(node.findFirst("thumbnails").list.lastOrNull()["url"].str)

    private fun parseDuration(text: String): Int =
        text.split(":").fold(0) { acc, part -> acc * 60 + (part.toIntOrNull() ?: 0) }

    private fun pageType(endpoint: JsonElement?): String =
        endpoint.findFirst("pageType").str.orEmpty()

    private data class Meta(
        var artist: String = "",
        var artistId: String? = null,
        var album: String? = null,
        var albumId: String? = null,
        var duration: Int = 0,
    )

    private fun meta(runs: List<JsonElement>): Meta {
        val m = Meta()
        val artists = mutableListOf<String>()
        val plain = mutableListOf<String>()
        for (run in runs) {
            val text = run["text"].str ?: continue
            val browse = run.path("navigationEndpoint", "browseEndpoint")
            val type = pageType(browse)
            when {
                type == "MUSIC_PAGE_TYPE_ARTIST" || type == "MUSIC_PAGE_TYPE_USER_CHANNEL" -> {
                    artists += text
                    if (m.artistId == null) m.artistId = browse["browseId"].str
                }
                type == "MUSIC_PAGE_TYPE_ALBUM" -> {
                    m.album = text
                    m.albumId = browse["browseId"].str
                }
                durationRegex.matches(text.trim()) -> m.duration = parseDuration(text.trim())
                text.trim() !in setOf("•", "&", ",", "") && text.trim() !in typeWords -> plain += text.trim()
            }
        }
        m.artist = if (artists.isNotEmpty()) {
            artists.joinToString(", ")
        } else {
            plain.firstOrNull { !it.endsWith(" views") && !it.endsWith(" plays") && !it.endsWith(" likes") && it.toIntOrNull() == null }.orEmpty()
        }
        return m
    }

    private fun isExplicit(r: JsonElement): Boolean =
        (r["badges"] ?: r["subtitleBadges"]).findAll("iconType").any { it.str == "MUSIC_EXPLICIT_BADGE" }

    private fun browseItem(browse: JsonElement?, title: String, subtitle: String, art: String?): Item? {
        val id = browse["browseId"].str ?: return null
        val type = pageType(browse)
        return when {
            type == "MUSIC_PAGE_TYPE_ALBUM" || id.startsWith("MPRE") -> AlbumItem(id, title, subtitle, art)
            type == "MUSIC_PAGE_TYPE_ARTIST" || type == "MUSIC_PAGE_TYPE_USER_CHANNEL" -> ArtistItem(id, title, subtitle, art)
            type == "MUSIC_PAGE_TYPE_PLAYLIST" || id.startsWith("VL") -> PlaylistItem(id.removePrefix("VL"), title, subtitle, art)
            else -> null
        }
    }

    fun listItem(r: JsonElement): Item? {
        val columns = r["flexColumns"].list.map { it.path("musicResponsiveListItemFlexColumnRenderer", "text") }
        val title = columns.firstOrNull().runsText
        if (title.isBlank()) return null
        val subtitleRuns = columns.drop(1).flatMap { it.runs + JsonObject(mapOf("text" to kotlinx.serialization.json.JsonPrimitive("•"))) }
        val art = thumbnail(r["thumbnail"])
        val watch = r.path("overlay").findFirst("watchEndpoint")
            ?: columns.firstOrNull().runs.firstOrNull().path("navigationEndpoint", "watchEndpoint")
        val videoId = r.path("playlistItemData", "videoId").str ?: watch["videoId"].str
        val browse = r.path("navigationEndpoint", "browseEndpoint")
        if (browse != null) {
            val subtitle = columns.drop(1).joinToString(" • ") { it.runsText }
            return browseItem(browse, title, subtitle, art)
        }
        if (videoId == null) return null
        val m = meta(subtitleRuns)
        if (m.duration == 0) {
            r["fixedColumns"].findFirst("text")?.let { t ->
                val text = t.runsText.trim()
                if (durationRegex.matches(text)) m.duration = parseDuration(text)
            }
        }
        val videoType = watch.findFirst("musicVideoType").str
        return SongItem(
            Track(
                id = videoId, title = title, artist = m.artist, artistId = m.artistId, album = m.album, albumId = m.albumId,
                art = art, durationSec = m.duration, explicit = isExplicit(r),
                isVideo = videoType != null && videoType != "MUSIC_VIDEO_TYPE_ATV",
            ),
        )
    }

    fun twoRowItem(r: JsonElement): Item? {
        val title = r["title"].runsText
        if (title.isBlank()) return null
        val art = thumbnail(r["thumbnailRenderer"])
        val endpoint = r["navigationEndpoint"]
        val subtitle = r["subtitle"].runsText
        endpoint["browseEndpoint"]?.let { return browseItem(it, title, subtitle, art) }
        val videoId = endpoint.path("watchEndpoint", "videoId").str ?: return null
        val m = meta(r["subtitle"].runs)
        val videoType = endpoint.findFirst("musicVideoType").str
        return SongItem(
            Track(
                id = videoId, title = title, artist = m.artist, artistId = m.artistId, art = art,
                explicit = isExplicit(r), isVideo = videoType != null && videoType != "MUSIC_VIDEO_TYPE_ATV",
            ),
        )
    }

    fun panelVideo(r: JsonElement): Track? {
        val id = r["videoId"].str ?: return null
        val m = meta(r["longBylineText"].runs)
        return Track(
            id = id, title = r["title"].runsText, artist = m.artist, artistId = m.artistId, album = m.album,
            albumId = m.albumId, art = thumbnail(r["thumbnail"]),
            durationSec = parseDuration(r["lengthText"].runsText), explicit = isExplicit(r),
        )
    }

    private fun item(content: JsonElement): Item? =
        content["musicResponsiveListItemRenderer"]?.let(::listItem)
            ?: content["musicTwoRowItemRenderer"]?.let(::twoRowItem)

    private val shelfKeys = setOf(
        "musicCarouselShelfRenderer", "musicShelfRenderer", "musicPlaylistShelfRenderer",
        "gridRenderer", "musicCardShelfRenderer",
    )

    fun shelves(root: JsonElement?): List<Shelf> {
        val out = mutableListOf<Shelf>()
        walk(root, out)
        return out
    }

    private fun walk(node: JsonElement?, out: MutableList<Shelf>) {
        when (node) {
            is JsonObject -> for ((key, value) in node) {
                if (key in shelfKeys) parseShelf(key, value)?.let { out += it } else walk(value, out)
            }
            is JsonArray -> node.forEach { walk(it, out) }
            else -> {}
        }
    }

    private fun parseShelf(kind: String, r: JsonElement): Shelf? {
        val items = mutableListOf<Item>()
        var title = ""
        var more: JsonElement? = null
        when (kind) {
            "musicCarouselShelfRenderer" -> {
                val header = r.path("header", "musicCarouselShelfBasicHeaderRenderer")
                title = header["title"].runsText
                more = header.path("moreContentButton", "buttonRenderer", "navigationEndpoint", "browseEndpoint")
                r["contents"].list.mapNotNullTo(items, ::item)
            }
            "musicShelfRenderer", "musicPlaylistShelfRenderer" -> {
                title = r["title"].runsText
                more = r.path("bottomEndpoint", "browseEndpoint")
                r["contents"].list.mapNotNullTo(items, ::item)
            }
            "gridRenderer" -> {
                title = r.path("header", "gridHeaderRenderer", "title").runsText
                r["items"].list.mapNotNullTo(items, ::item)
            }
            "musicCardShelfRenderer" -> {
                title = "Top result"
                val name = r["title"].runsText
                val art = thumbnail(r["thumbnail"])
                val subtitle = r["subtitle"].runsText
                val endpoint = r["title"].runs.firstOrNull()["navigationEndpoint"]
                val videoId = endpoint.path("watchEndpoint", "videoId").str
                if (videoId != null) {
                    val m = meta(r["subtitle"].runs)
                    items += SongItem(Track(videoId, name, m.artist, m.artistId, m.album, m.albumId, art, m.duration))
                } else {
                    browseItem(endpoint["browseEndpoint"], name, subtitle, art)?.let { items += it }
                }
                r["contents"].list.mapNotNullTo(items, ::item)
            }
        }
        if (items.isEmpty()) return null
        return Shelf(title, items, more["browseId"].str, more["params"].str)
    }

    fun continuation(root: JsonElement?): String? =
        root.findFirst("continuationCommand")["token"].str
            ?: root.findFirst("nextContinuationData")["continuation"].str
            ?: root.findFirst("nextRadioContinuationData")["continuation"].str

    fun chips(root: JsonElement?): List<Chip> = root.findAll("chipCloudChipRenderer").mapNotNull { chip ->
        val browse = chip.path("navigationEndpoint", "browseEndpoint")
        val params = browse["params"].str ?: return@mapNotNull null
        Chip(chip["text"].runsText, params, browse["browseId"].str ?: "FEmusic_home")
    }

    /** Full page: header information plus shelves. */
    fun page(root: JsonElement): Page {
        val header = listOf(
            "musicImmersiveHeaderRenderer", "musicResponsiveHeaderRenderer",
            "musicDetailHeaderRenderer", "musicVisualHeaderRenderer",
        ).firstNotNullOfOrNull { root.findFirst(it) }
        val title = header["title"].runsText
        val strap = header["straplineTextOne"].runsText
        val sub = header["subtitle"].runsText
        val description = header["description"].findFirst("description")?.runsText
            ?: header["description"].runsText
        val art = header?.let { thumbnail(it["thumbnail"] ?: it["foregroundThumbnail"]) }
        val shelves = shelves(root)
        return Page(
            title = title,
            subtitle = listOf(strap, sub).filter { it.isNotBlank() }.joinToString(" • "),
            description = description,
            art = art,
            shelves = shelves,
            tracks = shelves.flatMap { it.items }.filterIsInstance<SongItem>().map { it.track },
            chips = chips(root),
            continuation = continuation(root),
        )
    }

    /** Album and playlist rows often omit artist or artwork. Borrow them from the header. */
    fun fillFromHeader(page: Page, albumId: String?, headerArtist: JsonElement?): Page {
        val artistRuns = headerArtist.findFirst("straplineTextOne").runs
        val m = meta(artistRuns)
        return page.copy(
            tracks = page.tracks.map {
                it.copy(
                    art = it.art ?: page.art,
                    artist = it.artist.ifBlank { m.artist },
                    artistId = it.artistId ?: m.artistId,
                    album = it.album ?: if (albumId != null) page.title else null,
                    albumId = it.albumId ?: albumId,
                )
            },
        )
    }
}
