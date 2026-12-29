package com.cadentelite.cadence.yt

import com.cadentelite.cadence.model.Track
import com.cadentelite.cadence.settings.MusicSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.StreamingService
import org.schabi.newpipe.extractor.stream.StreamInfoItem

/**
 * SoundCloud and Bandcamp through the stream extractor. Their track ids are "sc:<url>" and
 * "bc:<url>", so the rest of the app can treat them like any other song.
 */
object OtherSources {
    fun service(id: String): StreamingService? = when {
        id.startsWith("sc:") -> ServiceList.SoundCloud
        id.startsWith("bc:") -> ServiceList.Bandcamp
        else -> null
    }

    fun url(id: String): String = when {
        service(id) != null -> id.substring(3)
        id.startsWith("js:") -> "https://www.jiosaavn.com/song/-/" + id.substring(3)
        id.startsWith("au:") -> "https://audius.co/tracks/" + id.substring(3)
        id.startsWith("ia:") -> "https://archive.org/details/" + id.substring(3).substringBefore('/')
        id.startsWith("rad:") -> id.substring(4)
        id.startsWith("sub:") -> "Cadence server track " + id.substring(4)
        else -> "https://music.youtube.com/watch?v=$id"
    }

    suspend fun search(source: MusicSource, query: String): List<Track> = withContext(Dispatchers.IO) {
        val (service, prefix) = when (source) {
            MusicSource.SOUNDCLOUD -> ServiceList.SoundCloud to "sc:"
            MusicSource.BANDCAMP -> ServiceList.Bandcamp to "bc:"
            else -> return@withContext emptyList()
        }
        val search = service.getSearchExtractor(query)
        search.fetchPage()
        search.initialPage.items.filterIsInstance<StreamInfoItem>().map { item ->
            Track(
                id = prefix + item.url,
                title = item.name,
                artist = item.uploaderName.orEmpty(),
                art = item.thumbnails.maxByOrNull { it.width }?.url,
                durationSec = item.duration.coerceAtLeast(0).toInt(),
            )
        }
    }
}
