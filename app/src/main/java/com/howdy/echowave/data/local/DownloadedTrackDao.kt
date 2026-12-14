package com.howdy.echowave.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadedTrackDao {
    @Query("SELECT * FROM downloaded_tracks WHERE trackKey = :key")
    suspend fun findByTrackKey(key: String): DownloadedTrackEntity?

    @Query("SELECT * FROM downloaded_tracks WHERE title = :title AND artist = :artist LIMIT 1")
    suspend fun findByTitleAndArtist(title: String, artist: String): DownloadedTrackEntity?

    @Query("SELECT * FROM downloaded_tracks ORDER BY downloadedAt DESC")
    suspend fun getAllList(): List<DownloadedTrackEntity>

    /** Reactive source of truth for the Downloads / Cache UI. */
    @Query("SELECT * FROM downloaded_tracks ORDER BY downloadedAt DESC")
    fun observeAll(): Flow<List<DownloadedTrackEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: DownloadedTrackEntity): Long

    @Delete
    suspend fun delete(entity: DownloadedTrackEntity): Int

    @Query("DELETE FROM downloaded_tracks")
    suspend fun deleteAll(): Int

    /** Mark when a downloaded track was last played. */
    @Query("UPDATE downloaded_tracks SET lastPlayedAtMs = :ts WHERE trackKey = :key")
    suspend fun updateLastPlayedAt(key: String, ts: Long)

    /** Find downloads older than [cutoffMs] that have never been played, or not played since [cutoffMs]. */
    @Query("""
        SELECT * FROM downloaded_tracks
        WHERE cacheExpiresAtMs IS NULL
          AND (lastPlayedAtMs < :cutoffMs
               OR (lastPlayedAtMs = 0 AND downloadedAt < :cutoffMs))
    """)
    suspend fun findStaleDownloads(cutoffMs: Long): List<DownloadedTrackEntity>

    /** Remove a downloaded track row by its key. */
    @Query("DELETE FROM downloaded_tracks WHERE trackKey = :key")
    suspend fun deleteByTrackKey(key: String): Int

    /** Remove a row when its file was deleted outside the download manager. */
    @Query("DELETE FROM downloaded_tracks WHERE filePath = :filePath")
    suspend fun deleteByFilePath(filePath: String): Int

    /**
     * Turn a temporary cache entry into a permanent download without moving or
     * re-downloading the file. Refreshes the retention clock as well.
     */
    @Query("""
        UPDATE downloaded_tracks
        SET cacheExpiresAtMs = NULL,
            lastPlayedAtMs = :nowMs
        WHERE trackKey = :key
    """)
    suspend fun promoteToPermanent(key: String, nowMs: Long): Int

    /** Find temporary cache entries whose expiry has passed. */
    @Query("""
        SELECT * FROM downloaded_tracks
        WHERE cacheExpiresAtMs IS NOT NULL
          AND cacheExpiresAtMs < :cutoffMs
    """)
    suspend fun findExpiredCache(cutoffMs: Long): List<DownloadedTrackEntity>
}
