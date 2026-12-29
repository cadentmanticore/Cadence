package com.cadentelite.cadence.model

import kotlinx.serialization.Serializable

/** A playable song, either streamed or stored on the device. */
@Serializable
data class Track(
    val id: String,
    val title: String,
    val artist: String = "",
    val artistId: String? = null,
    val album: String? = null,
    val albumId: String? = null,
    val art: String? = null,
    val durationSec: Int = 0,
    val localUri: String? = null,
    val explicit: Boolean = false,
    val isVideo: Boolean = false,
) {
    val isLocal: Boolean get() = localUri != null
}

sealed interface Item {
    val key: String
    val title: String
    val subtitle: String
    val art: String?
}

data class SongItem(val track: Track) : Item {
    override val key get() = "s" + track.id
    override val title get() = track.title
    override val subtitle get() = track.artist
    override val art get() = track.art
}

data class AlbumItem(
    val id: String,
    override val title: String,
    override val subtitle: String,
    override val art: String?,
) : Item {
    override val key get() = "al$id"
}

data class ArtistItem(
    val id: String,
    override val title: String,
    override val subtitle: String,
    override val art: String?,
) : Item {
    override val key get() = "ar$id"
}

data class PlaylistItem(
    val id: String,
    override val title: String,
    override val subtitle: String,
    override val art: String?,
) : Item {
    override val key get() = "pl$id"
}

data class Shelf(
    val title: String,
    val items: List<Item>,
    val moreId: String? = null,
    val moreParams: String? = null,
)

data class Chip(val title: String, val params: String?, val browseId: String = "FEmusic_home")

data class Page(
    val title: String = "",
    val subtitle: String = "",
    val description: String = "",
    val art: String? = null,
    val shelves: List<Shelf> = emptyList(),
    val tracks: List<Track> = emptyList(),
    val chips: List<Chip> = emptyList(),
    val continuation: String? = null,
)

fun formatDuration(seconds: Long): String {
    val s = seconds.coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}
