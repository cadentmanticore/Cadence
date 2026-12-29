package com.cadentelite.cadence.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.cadentelite.cadence.download.DownloadWorker
import com.cadentelite.cadence.model.Track
import com.cadentelite.cadence.settings.SettingsStore
import com.cadentelite.cadence.yt.YouTubeMusic
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Everything the user owns: likes, playlists, downloads and the songs on this phone. */
class Library(
    private val context: Context,
    private val scope: CoroutineScope,
    val dao: CadenceDao,
    private val settings: SettingsStore,
    private val music: YouTubeMusic,
) {
    val likedIds: StateFlow<Set<String>> =
        dao.likedIds().map { it.toSet() }.stateIn(scope, SharingStarted.Eagerly, emptySet())

    private val localState = MutableStateFlow<List<Track>>(emptyList())
    val local: StateFlow<List<Track>> = localState

    suspend fun remember(track: Track) {
        dao.insertSong(SongEntity.from(track))
    }

    suspend fun remember(tracks: List<Track>) {
        tracks.forEach { dao.insertSong(SongEntity.from(it)) }
    }

    fun toggleLike(track: Track) {
        scope.launch {
            remember(track)
            val liked = dao.song(track.id)?.likedAt == null
            dao.setLiked(track.id, if (liked) System.currentTimeMillis() else null)
            val s = settings.value
            if (!track.isLocal && s.syncLikes && music.api.signedIn) {
                runCatching { music.setLiked(track.id, liked) }
            }
            if (liked && s.autoDownloadLiked) download(track)
        }
    }

    /** Pulls liked songs from the signed in account into this library. Returns how many arrived. */
    suspend fun syncLikedFromAccount(): Int {
        val tracks = music.likedSongs()
        val now = System.currentTimeMillis()
        tracks.forEachIndexed { index, t ->
            remember(t)
            if (dao.song(t.id)?.likedAt == null) dao.setLiked(t.id, now - index * 1000L)
        }
        return tracks.size
    }

    suspend fun createPlaylist(name: String, tracks: List<Track> = emptyList()): Long {
        val id = dao.insertPlaylist(PlaylistEntity(name = name.trim().ifBlank { "New playlist" }))
        addToPlaylist(id, tracks)
        return id
    }

    suspend fun addToPlaylist(id: Long, tracks: List<Track>) {
        remember(tracks)
        var position = dao.maxPosition(id)
        dao.addPlaylistSongs(tracks.map { PlaylistSong(id, it.id, ++position) })
    }

    suspend fun deletePlaylist(id: Long) {
        dao.clearPlaylist(id)
        dao.deletePlaylistRow(id)
    }

    /** Accepts a playlist link or bare id from YouTube or YouTube Music. */
    suspend fun importPlaylist(input: String): Int {
        val text = input.trim()
        val id = Regex("[?&]list=([A-Za-z0-9_-]+)").find(text)?.groupValues?.get(1)
            ?: text.takeIf { it.matches(Regex("[A-Za-z0-9_-]{10,}")) }
            ?: error("That doesn't look like a playlist link")
        val page = music.playlist(id, limit = 2000)
        if (page.tracks.isEmpty()) error("No songs found. Is the playlist public?")
        createPlaylist(page.title.ifBlank { "Imported playlist" }, page.tracks)
        return page.tracks.size
    }

    // ---- Downloads ----

    fun downloadDir(): File = File(context.filesDir, "downloads").apply { mkdirs() }

    fun download(track: Track) {
        // Live radio never ends, so there is nothing to save.
        if (track.isLocal || track.id.startsWith("rad:")) return
        scope.launch {
            remember(track)
            val existing = dao.song(track.id)
            if (existing?.downloadState == SongEntity.DOWNLOAD_DONE && existing.downloadPath?.let { File(it).exists() } == true) return@launch
            dao.setDownload(track.id, SongEntity.DOWNLOAD_RUNNING, null)
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (settings.value.downloadWifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "download_${track.id}",
                ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<DownloadWorker>()
                    .setInputData(workDataOf("id" to track.id))
                    .setConstraints(constraints)
                    .addTag("downloads")
                    .build(),
            )
        }
    }

    fun removeDownload(id: String) {
        scope.launch(Dispatchers.IO) {
            WorkManager.getInstance(context).cancelUniqueWork("download_$id")
            dao.downloadPath(id)?.let { File(it).delete() }
            dao.setDownload(id, SongEntity.DOWNLOAD_NONE, null)
        }
    }

    // ---- Music stored on the phone ----

    suspend fun scanLocal() = withContext(Dispatchers.IO) {
        val result = mutableListOf<Track>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
        )
        val minimum = if (settings.value.hideShortLocal) 30_000 else 0
        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= $minimum",
                null,
                "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC",
            )?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    val artist = c.getString(2).orEmpty().takeUnless { it == "<unknown>" }.orEmpty()
                    result += Track(
                        id = "local:$id",
                        title = c.getString(1) ?: "Unknown",
                        artist = artist,
                        album = c.getString(3),
                        art = ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), c.getLong(4)).toString(),
                        durationSec = (c.getLong(5) / 1000).toInt(),
                        localUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id).toString(),
                    )
                }
            }
        }
        localState.value = result
    }

    suspend fun resetHistory() {
        dao.clearEvents()
        dao.resetPlayStats()
    }

    suspend fun likedTracks(): List<Track> = dao.liked().first().map { it.toTrack() }
}
