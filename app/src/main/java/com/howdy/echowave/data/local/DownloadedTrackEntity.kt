package com.howdy.echowave.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "downloaded_tracks",
    indices = [
        Index("artist"),
        Index("downloadedAt"),
    ],
)
data class DownloadedTrackEntity(
    @PrimaryKey val trackKey: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val artworkUrl: String? = null,
    val filePath: String,
    val mediaStoreUri: String? = null,
    val mimeType: String,
    val durationMs: Long? = null,
    val sizeBytes: Long? = null,
    val quality: String,
    val downloadedAt: Long = System.currentTimeMillis(),
)
