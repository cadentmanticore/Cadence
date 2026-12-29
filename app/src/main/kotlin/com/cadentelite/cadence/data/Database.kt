package com.cadentelite.cadence.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import com.cadentelite.cadence.model.Track
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "songs")
data class SongEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val artistId: String?,
    val album: String?,
    val albumId: String?,
    val art: String?,
    val durationSec: Int,
    val localUri: String?,
    val explicit: Boolean,
    val isVideo: Boolean,
    val likedAt: Long? = null,
    val downloadPath: String? = null,
    val downloadState: Int = DOWNLOAD_NONE,
    val playCount: Int = 0,
    val playedMs: Long = 0,
    val lastPlayed: Long = 0,
) {
    fun toTrack() = Track(id, title, artist, artistId, album, albumId, art, durationSec, localUri, explicit, isVideo)

    companion object {
        const val DOWNLOAD_NONE = 0
        const val DOWNLOAD_RUNNING = 1
        const val DOWNLOAD_DONE = 2
        const val DOWNLOAD_FAILED = 3

        fun from(t: Track) = SongEntity(
            t.id, t.title, t.artist, t.artistId, t.album, t.albumId, t.art, t.durationSec, t.localUri, t.explicit, t.isVideo,
        )
    }
}

@Serializable
@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
)

data class PlaylistSummary(val id: Long, val name: String, val count: Int, val art: String?)

@Serializable
@Entity(tableName = "playlist_songs", primaryKeys = ["playlistId", "songId"], indices = [Index("songId")])
data class PlaylistSong(val playlistId: Long, val songId: String, val position: Int)

@Serializable
@Entity(tableName = "play_events", indices = [Index("songId"), Index("at")])
data class PlayEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val songId: String,
    val at: Long,
    val ms: Long,
)

@Serializable
@Entity(tableName = "search_history")
data class SearchEntry(@PrimaryKey val query: String, val at: Long)

@Entity(tableName = "lyrics")
data class LyricsEntity(
    @PrimaryKey val songId: String,
    val synced: String?,
    val plain: String?,
    val source: String,
    val offsetMs: Long = 0,
)

data class TopSong(val id: String, val title: String, val artist: String, val art: String?, val plays: Int, val ms: Long)
data class TopArtist(val artist: String, val artistId: String?, val art: String?, val plays: Int, val ms: Long)

@Dao
interface CadenceDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertSong(song: SongEntity): Long
    @Upsert suspend fun upsertSongs(songs: List<SongEntity>)
    @Query("SELECT * FROM songs WHERE id = :id") suspend fun song(id: String): SongEntity?
    @Query("SELECT * FROM songs WHERE id = :id") fun songFlow(id: String): Flow<SongEntity?>
    @Query("SELECT * FROM songs WHERE likedAt IS NOT NULL ORDER BY likedAt DESC") fun liked(): Flow<List<SongEntity>>
    @Query("SELECT id FROM songs WHERE likedAt IS NOT NULL") fun likedIds(): Flow<List<String>>
    @Query("SELECT * FROM songs WHERE downloadState != 0 ORDER BY title COLLATE NOCASE") fun downloads(): Flow<List<SongEntity>>
    @Query("SELECT downloadPath FROM songs WHERE id = :id AND downloadState = 2") suspend fun downloadPath(id: String): String?
    @Query("UPDATE songs SET likedAt = :at WHERE id = :id") suspend fun setLiked(id: String, at: Long?)
    @Query("UPDATE songs SET downloadState = :state, downloadPath = :path WHERE id = :id") suspend fun setDownload(id: String, state: Int, path: String?)
    @Query("UPDATE songs SET playCount = playCount + :plays, playedMs = playedMs + :ms, lastPlayed = :at WHERE id = :id")
    suspend fun addPlay(id: String, plays: Int, ms: Long, at: Long)

    @Query("SELECT * FROM songs WHERE lastPlayed > 0 ORDER BY lastPlayed DESC LIMIT :limit") fun recent(limit: Int): Flow<List<SongEntity>>
    @Query("SELECT * FROM songs WHERE playCount > 0 ORDER BY playCount DESC, playedMs DESC LIMIT :limit") fun mostPlayed(limit: Int): Flow<List<SongEntity>>

    @Insert suspend fun addEvent(event: PlayEvent)
    @Query(
        "SELECT s.id AS id, s.title AS title, s.artist AS artist, s.art AS art, COUNT(e.id) AS plays, SUM(e.ms) AS ms " +
            "FROM play_events e JOIN songs s ON s.id = e.songId WHERE e.at >= :since GROUP BY s.id ORDER BY plays DESC, ms DESC LIMIT 25",
    )
    fun topSongs(since: Long): Flow<List<TopSong>>

    @Query(
        "SELECT s.artist AS artist, MAX(s.artistId) AS artistId, MAX(s.art) AS art, COUNT(e.id) AS plays, SUM(e.ms) AS ms " +
            "FROM play_events e JOIN songs s ON s.id = e.songId WHERE e.at >= :since AND s.artist != '' GROUP BY s.artist ORDER BY ms DESC LIMIT 15",
    )
    fun topArtists(since: Long): Flow<List<TopArtist>>

    @Query("SELECT COALESCE(SUM(ms), 0) FROM play_events WHERE at >= :since") fun listenedMs(since: Long): Flow<Long>
    @Query("SELECT COUNT(*) FROM play_events WHERE at >= :since") fun playsSince(since: Long): Flow<Int>
    @Query("DELETE FROM play_events") suspend fun clearEvents()
    @Query("UPDATE songs SET lastPlayed = 0, playCount = 0, playedMs = 0") suspend fun resetPlayStats()

    @Insert suspend fun insertPlaylist(playlist: PlaylistEntity): Long
    @Query("UPDATE playlists SET name = :name WHERE id = :id") suspend fun renamePlaylist(id: Long, name: String)
    @Query("DELETE FROM playlists WHERE id = :id") suspend fun deletePlaylistRow(id: Long)
    @Query("DELETE FROM playlist_songs WHERE playlistId = :id") suspend fun clearPlaylist(id: Long)
    @Query(
        "SELECT p.id AS id, p.name AS name, COUNT(ps.songId) AS count, " +
            "(SELECT s.art FROM playlist_songs x JOIN songs s ON s.id = x.songId WHERE x.playlistId = p.id ORDER BY x.position LIMIT 1) AS art " +
            "FROM playlists p LEFT JOIN playlist_songs ps ON ps.playlistId = p.id GROUP BY p.id ORDER BY p.createdAt DESC",
    )
    fun playlists(): Flow<List<PlaylistSummary>>
    @Query("SELECT * FROM playlists WHERE id = :id") fun playlist(id: Long): Flow<PlaylistEntity?>
    @Query("SELECT s.* FROM playlist_songs p JOIN songs s ON s.id = p.songId WHERE p.playlistId = :id ORDER BY p.position")
    fun playlistSongs(id: Long): Flow<List<SongEntity>>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addPlaylistSongs(rows: List<PlaylistSong>)
    @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_songs WHERE playlistId = :id") suspend fun maxPosition(id: Long): Int
    @Query("DELETE FROM playlist_songs WHERE playlistId = :id AND songId = :songId") suspend fun removeFromPlaylist(id: Long, songId: String)

    @Transaction
    suspend fun reorderPlaylist(id: Long, songIds: List<String>) {
        clearPlaylist(id)
        addPlaylistSongs(songIds.mapIndexed { i, s -> PlaylistSong(id, s, i) })
    }

    @Upsert suspend fun addSearch(entry: SearchEntry)
    @Query("SELECT * FROM search_history ORDER BY at DESC LIMIT 20") fun searches(): Flow<List<SearchEntry>>
    @Query("DELETE FROM search_history WHERE `query` = :query") suspend fun deleteSearch(query: String)
    @Query("DELETE FROM search_history") suspend fun clearSearches()

    @Query("SELECT * FROM lyrics WHERE songId = :id") suspend fun lyrics(id: String): LyricsEntity?
    @Upsert suspend fun saveLyrics(entity: LyricsEntity)
    @Query("DELETE FROM lyrics WHERE songId = :id") suspend fun deleteLyrics(id: String)

    // Backup
    @Query("SELECT * FROM songs WHERE likedAt IS NOT NULL OR playCount > 0 OR id IN (SELECT songId FROM playlist_songs)")
    suspend fun backupSongs(): List<SongEntity>
    @Query("SELECT * FROM playlists") suspend fun allPlaylists(): List<PlaylistEntity>
    @Query("SELECT * FROM playlist_songs") suspend fun allPlaylistSongs(): List<PlaylistSong>
    @Query("SELECT * FROM play_events") suspend fun allEvents(): List<PlayEvent>
    @Upsert suspend fun upsertEvents(items: List<PlayEvent>)
}

@Database(
    entities = [SongEntity::class, PlaylistEntity::class, PlaylistSong::class, PlayEvent::class, SearchEntry::class, LyricsEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class CadenceDatabase : RoomDatabase() {
    abstract fun dao(): CadenceDao

    companion object {
        // A new file name, so data from older Cadence builds can never crash the new schema.
        fun create(context: Context): CadenceDatabase =
            Room.databaseBuilder(context, CadenceDatabase::class.java, "cadence_v4.db").build()
    }
}
