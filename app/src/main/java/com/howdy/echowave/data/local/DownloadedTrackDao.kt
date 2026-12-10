package com.howdy.echowave.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface DownloadedTrackDao {
    @Query("SELECT * FROM downloaded_tracks WHERE trackKey = :key")
    suspend fun findByTrackKey(key: String): DownloadedTrackEntity?

    @Query("SELECT * FROM downloaded_tracks WHERE title = :title AND artist = :artist LIMIT 1")
    suspend fun findByTitleAndArtist(title: String, artist: String): DownloadedTrackEntity?

    @Query("SELECT * FROM downloaded_tracks ORDER BY downloadedAt DESC")
    suspend fun getAllList(): List<DownloadedTrackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: DownloadedTrackEntity): Long

    @Delete
    suspend fun delete(entity: DownloadedTrackEntity): Int

    @Query("DELETE FROM downloaded_tracks")
    suspend fun deleteAll(): Int
}
