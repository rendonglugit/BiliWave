package com.biliwave.core.database

import androidx.room.ConstructedBy
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "bili_session")
data class BiliSessionEntity(
    @PrimaryKey val id: Int = 1,
    val sessData: String,
    val biliJct: String,
    val dedeUserId: String,
    val mid: Long,
    val uname: String,
    val faceUrl: String,
    val updatedAtMs: Long,
)

@Entity(tableName = "local_playlists")
data class LocalPlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val coverUrl: String? = null,
    val createdAtMs: Long,
)

@Entity(tableName = "playlist_tracks", primaryKeys = ["playlistId", "bvid", "cid"])
data class PlaylistTrackEntity(
    val playlistId: Long,
    val bvid: String,
    val aid: Long,
    val cid: Long,
    val pageIndex: Int,
    val title: String,
    val partTitle: String?,
    val uploaderName: String,
    val uploaderMid: Long,
    val coverUrl: String,
    val durationMs: Long,
    val addedAtMs: Long,
)

@Entity(tableName = "playback_progress", primaryKeys = ["bvid", "cid"])
data class PlaybackProgressEntity(
    val bvid: String,
    val cid: Long,
    val pageIndex: Int,
    val lastPositionMs: Long,
    val durationMs: Long,
    val updatedAtMs: Long,
)

@Entity(tableName = "offline_tracks", primaryKeys = ["bvid", "cid"])
data class OfflineTrackEntity(
    val bvid: String,
    val aid: Long,
    val cid: Long,
    val pageIndex: Int,
    val title: String,
    val partTitle: String?,
    val uploaderName: String,
    val uploaderMid: Long,
    val coverUrl: String,
    val durationMs: Long,
    val localFilePath: String,
    val mimeType: String,
    val bitrateKbps: Int,
    val fileSizeBytes: Long,
    val downloadedAtMs: Long,
)

@Entity(tableName = "recent_plays", primaryKeys = ["bvid", "cid"])
data class RecentPlayEntity(
    val bvid: String,
    val aid: Long,
    val cid: Long,
    val pageIndex: Int,
    val title: String,
    val partTitle: String?,
    val uploaderName: String,
    val uploaderMid: Long,
    val coverUrl: String,
    val durationMs: Long,
    val playedAtMs: Long,
)

@Entity(tableName = "app_settings")
data class AppSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val preferredQualityKey: String,
    val sponsorBlockEnabled: Boolean,
    val syncHistoryToBili: Boolean,
    val shuffleEnabled: Boolean = false,
    val repeatModeName: String = "OFF",
    val lastQueueIndex: Int = -1,
    val lastQueuePositionMs: Long = 0L,
)

@Entity(tableName = "saved_queue")
data class SavedQueueTrackEntity(
    @PrimaryKey val positionIndex: Int,
    val bvid: String,
    val aid: Long,
    val cid: Long,
    val pageIndex: Int,
    val title: String,
    val partTitle: String?,
    val uploaderName: String,
    val uploaderMid: Long,
    val coverUrl: String,
    val durationMs: Long,
)

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey val keyword: String,
    val searchedAtMs: Long,
)

@Dao
interface BiliWaveDao {
    @Query("SELECT * FROM bili_session WHERE id = 1 LIMIT 1")
    suspend fun getSession(): BiliSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveSession(session: BiliSessionEntity)

    @Query("DELETE FROM bili_session")
    suspend fun clearSession()

    @Query("SELECT * FROM local_playlists ORDER BY createdAtMs DESC")
    fun observePlaylists(): Flow<List<LocalPlaylistEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylist(playlist: LocalPlaylistEntity): Long

    @Query("DELETE FROM local_playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Query("UPDATE local_playlists SET name = :name WHERE id = :playlistId")
    suspend fun renamePlaylist(playlistId: Long, name: String)

    @Query("SELECT * FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY addedAtMs ASC")
    fun observePlaylistTracks(playlistId: Long): Flow<List<PlaylistTrackEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylistTrack(track: PlaylistTrackEntity)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND bvid = :bvid AND cid = :cid")
    suspend fun removePlaylistTrack(playlistId: Long, bvid: String, cid: Long)

    @Query("SELECT * FROM playback_progress WHERE bvid = :bvid AND cid = :cid LIMIT 1")
    suspend fun getProgress(bvid: String, cid: Long): PlaybackProgressEntity?

    @Query("SELECT * FROM playback_progress WHERE bvid = :bvid")
    fun observeProgressForBvid(bvid: String): Flow<List<PlaybackProgressEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveProgress(progress: PlaybackProgressEntity)

    @Query("SELECT * FROM offline_tracks ORDER BY downloadedAtMs DESC")
    fun observeOfflineTracks(): Flow<List<OfflineTrackEntity>>

    @Query("SELECT * FROM offline_tracks WHERE bvid = :bvid AND cid = :cid LIMIT 1")
    suspend fun getOfflineTrack(bvid: String, cid: Long): OfflineTrackEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOfflineTrack(track: OfflineTrackEntity)

    @Query("DELETE FROM offline_tracks WHERE bvid = :bvid AND cid = :cid")
    suspend fun deleteOfflineTrack(bvid: String, cid: Long)

    @Query("SELECT * FROM recent_plays ORDER BY playedAtMs DESC LIMIT 100")
    fun observeRecentPlays(): Flow<List<RecentPlayEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecentPlay(item: RecentPlayEntity)

    @Query("DELETE FROM recent_plays")
    suspend fun clearRecentPlays()

    @Query("SELECT * FROM app_settings WHERE id = 1 LIMIT 1")
    suspend fun getSettings(): AppSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveSettings(settings: AppSettingsEntity)

    @Query("SELECT * FROM saved_queue ORDER BY positionIndex ASC")
    suspend fun getSavedQueue(): List<SavedQueueTrackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSavedQueue(items: List<SavedQueueTrackEntity>)

    @Query("DELETE FROM saved_queue")
    suspend fun clearSavedQueue()

    @Transaction
    suspend fun replaceSavedQueue(items: List<SavedQueueTrackEntity>) {
        clearSavedQueue()
        if (items.isNotEmpty()) {
            insertSavedQueue(items)
        }
    }

    @Query("SELECT * FROM search_history ORDER BY searchedAtMs DESC LIMIT 20")
    fun observeSearchHistory(): Flow<List<SearchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSearchHistory(item: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE keyword = :keyword")
    suspend fun deleteSearchHistory(keyword: String)

    @Query("DELETE FROM search_history")
    suspend fun clearSearchHistory()
}

@Database(
    entities = [
        BiliSessionEntity::class,
        LocalPlaylistEntity::class,
        PlaylistTrackEntity::class,
        PlaybackProgressEntity::class,
        OfflineTrackEntity::class,
        RecentPlayEntity::class,
        AppSettingsEntity::class,
        SavedQueueTrackEntity::class,
        SearchHistoryEntity::class,
    ],
    version = 7,
    exportSchema = true,
)
@ConstructedBy(BiliWaveDatabaseConstructor::class)
abstract class BiliWaveDatabase : RoomDatabase() {
    abstract fun biliWaveDao(): BiliWaveDao
}

@Suppress("NO_ACTUAL_FOR_EXPECT")
expect object BiliWaveDatabaseConstructor : RoomDatabaseConstructor<BiliWaveDatabase> {
    override fun initialize(): BiliWaveDatabase
}

expect fun createDatabaseBuilder(): RoomDatabase.Builder<BiliWaveDatabase>

private val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `search_history` (`keyword` TEXT NOT NULL, `searchedAtMs` INTEGER NOT NULL, PRIMARY KEY(`keyword`))"
        )
    }
}

fun buildBiliWaveDatabase(): BiliWaveDatabase {
    return createDatabaseBuilder()
        .addMigrations(MIGRATION_6_7)
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
}
