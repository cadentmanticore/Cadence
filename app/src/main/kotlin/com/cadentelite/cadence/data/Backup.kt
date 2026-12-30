package com.cadentelite.cadence.data

import android.content.Context
import android.net.Uri
import com.cadentelite.cadence.settings.Settings
import com.cadentelite.cadence.settings.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Serializable
data class BackupFile(
    val app: String = "cadence",
    val version: Int = 1,
    val createdAt: Long = System.currentTimeMillis(),
    val settings: Settings? = null,
    val songs: List<SongEntity> = emptyList(),
    val playlists: List<PlaylistEntity> = emptyList(),
    val playlistSongs: List<PlaylistSong> = emptyList(),
    val events: List<PlayEvent> = emptyList(),
)

/** Export, import and daily automatic snapshots. The Google session is never included. */
class Backup(private val context: Context, private val dao: CadenceDao, private val store: SettingsStore) {
    private val dir get() = File(context.filesDir, "backups").apply { mkdirs() }

    private suspend fun snapshot(): String {
        val file = BackupFile(
            // Tokens and keys stay on this phone: backup files get shared and synced.
            settings = store.value.copy(aiKey = "", deeplKey = "", subsonicPassword = "", webdavPassword = "", listenBrainzToken = "", lastFmKey = "", lastFmSecret = "", lastFmSession = "", appLock = false, extra = store.value.extra.copy(spotifyClientSecret = "", musixmatchKey = "", resonanceToken = "", discordWebhook = "", pinHash = "", backupFolder = "")),
            songs = dao.backupSongs().map { it.copy(downloadPath = null, downloadState = 0) },
            playlists = dao.allPlaylists(),
            playlistSongs = dao.allPlaylistSongs(),
            events = dao.allEvents(),
        )
        return store.json.encodeToString(BackupFile.serializer(), file)
    }

    suspend fun snapshotText(): String = withContext(Dispatchers.IO) { snapshot() }
    suspend fun restoreText(text: String) = withContext(Dispatchers.IO) { restore(text) }

    suspend fun exportTo(uri: Uri) = withContext(Dispatchers.IO) {
        val data = snapshot().toByteArray()
        context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(data) } ?: error("Couldn't write the file")
    }

    suspend fun importFrom(uri: Uri) = withContext(Dispatchers.IO) {
        val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } ?: error("Couldn't read the file")
        restore(text)
    }

    suspend fun restoreSnapshot(file: File) = withContext(Dispatchers.IO) { restore(file.readText()) }

    private suspend fun restore(text: String) {
        val backup = store.json.decodeFromString(BackupFile.serializer(), text)
        require(backup.app == "cadence") { "This is not a Cadence backup" }
        // Keep existing download information for songs already on this phone.
        val merged = backup.songs.map { song ->
            val current = dao.song(song.id)
            song.copy(downloadPath = current?.downloadPath, downloadState = current?.downloadState ?: 0)
        }
        dao.upsertSongs(merged)
        // Playlists and history are merged, never overwritten.
        val existing = dao.allPlaylists()
        val ids = backup.playlists.associate { p ->
            val match = existing.firstOrNull { it.name == p.name && it.createdAt == p.createdAt }
            p.id to (match?.id ?: dao.insertPlaylist(p.copy(id = 0)))
        }
        dao.addPlaylistSongs(backup.playlistSongs.mapNotNull { row -> ids[row.playlistId]?.let { row.copy(playlistId = it) } })
        val known = dao.allEvents().map { it.songId to it.at }.toHashSet()
        dao.upsertEvents(backup.events.filter { (it.songId to it.at) !in known }.map { it.copy(id = 0) })
        backup.settings?.let { restored ->
            store.update {
                restored.copy(onboarded = true, aiKey = it.aiKey, deeplKey = it.deeplKey, subsonicPassword = it.subsonicPassword, webdavPassword = it.webdavPassword, listenBrainzToken = it.listenBrainzToken, lastFmKey = it.lastFmKey, lastFmSecret = it.lastFmSecret, lastFmSession = it.lastFmSession, appLock = it.appLock, extra = restored.extra.copy(spotifyClientSecret = it.spotifyClientSecret, musixmatchKey = it.musixmatchKey, resonanceToken = it.resonanceToken, discordWebhook = it.discordWebhook, pinHash = it.pinHash, backupFolder = it.backupFolder))
            }
        }
    }

    // ---- Cloud copy on any WebDAV server (Nextcloud, ownCloud, many NAS boxes) ----

    private fun davRequest(): okhttp3.Request.Builder {
        val s = store.value
        require(s.webdavUrl.startsWith("http")) { "Set the WebDAV folder address first" }
        return okhttp3.Request.Builder().url(s.webdavUrl.trimEnd('/') + "/cadence-backup.json")
            .header("Authorization", okhttp3.Credentials.basic(s.webdavUser, s.webdavPassword))
    }

    suspend fun upload(http: okhttp3.OkHttpClient) = withContext(Dispatchers.IO) {
        val body = snapshot().toByteArray().let { okhttp3.RequestBody.create(null, it) }
        http.newCall(davRequest().put(body).build()).execute().use { check(it.isSuccessful) { "Server answered ${it.code}" } }
    }

    suspend fun download(http: okhttp3.OkHttpClient) = withContext(Dispatchers.IO) {
        val text = http.newCall(davRequest().build()).execute().use {
            check(it.isSuccessful) { "Server answered ${it.code}" }
            it.body!!.string()
        }
        restore(text)
    }

    /**
     * Keeps one backup file up to date wherever the user created it: Google Drive, OneDrive, Dropbox,
     * Nextcloud or local storage, through Android's own file providers (no account keys needed).
     */
    suspend fun syncChosenFile(force: Boolean = false) {
        val s = store.value
        if (s.backupFolder.isEmpty()) return
        val due = s.lastFolderBackup + s.backupEveryHours.coerceAtLeast(1) * 3_600_000L
        if (!force && System.currentTimeMillis() < due) return
        exportTo(Uri.parse(s.backupFolder))
        store.update { it.copy(extra = it.extra.copy(lastFolderBackup = System.currentTimeMillis())) }
    }

    fun snapshots(): List<File> = dir.listFiles()?.sortedByDescending { it.name }.orEmpty()

    suspend fun autoSnapshot() = withContext(Dispatchers.IO) {
        if (!store.value.autoBackup) return@withContext
        val name = "auto-" + SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) + ".json"
        runCatching { File(dir, name).writeText(snapshot()) }
        snapshots().drop(7).forEach { it.delete() }
    }
}
