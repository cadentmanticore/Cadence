package com.cadentelite.cadence.playback

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.cadentelite.cadence.model.Track
import kotlinx.serialization.json.Json

private const val EXTRA = "cadence.track"
private val json = Json { ignoreUnknownKeys = true }

fun Track.toMediaItem(mediaId: String = id): MediaItem {
    val extras = Bundle().apply { putString(EXTRA, json.encodeToString(Track.serializer(), this@toMediaItem)) }
    return MediaItem.Builder()
        .setMediaId(mediaId)
        .setUri(localUri?.let(Uri::parse) ?: Uri.parse("$SONG_SCHEME://song/${Uri.encode(id)}"))
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setAlbumTitle(album)
                .setArtworkUri(art?.let(Uri::parse))
                .setIsBrowsable(false)
                .setIsPlayable(true)
                .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                .setExtras(extras)
                .build(),
        )
        .build()
}

fun MediaItem.toTrack(): Track? {
    mediaMetadata.extras?.getString(EXTRA)?.let { raw ->
        runCatching { return json.decodeFromString(Track.serializer(), raw) }
    }
    if (mediaId.isBlank()) return null
    return Track(
        id = mediaId,
        title = mediaMetadata.title?.toString() ?: return null,
        artist = mediaMetadata.artist?.toString().orEmpty(),
        art = mediaMetadata.artworkUri?.toString(),
    )
}
