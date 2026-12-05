package com.howdy.echowave.data.repository

import com.howdy.echowave.data.local.PlaylistDao
import com.howdy.echowave.data.local.PlaylistEntity
import com.howdy.echowave.data.local.PlaylistTrackEntity
import com.howdy.echowave.data.local.TrackDao
import com.howdy.echowave.data.local.TrackEntity
import com.howdy.echowave.core.common.AppResult
import com.howdy.echowave.domain.repository.LocalAudioRepository
import com.howdy.echowave.domain.model.Playlist
import com.howdy.echowave.domain.model.SearchFilter
import com.howdy.echowave.domain.model.SearchItem
import com.howdy.echowave.domain.model.Track
import com.howdy.echowave.domain.repository.LibraryRepository
import com.howdy.echowave.domain.repository.MusicRepository
import com.howdy.echowave.domain.source.MusicSource
import com.howdy.echowave.domain.source.StreamResolver
import com.howdy.echowave.domain.source.StreamInfo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private fun Track.toEntity(favorite: Boolean = false, lastPlayedAt: Long? = null) = TrackEntity(
    id, title, artist, album, artworkUrl, durationMs, favorite, lastPlayedAt,
)
private fun TrackEntity.toDomain() = Track(id, title, artist, album, artworkUrl, durationMs)

class MusicRepositoryImpl(
    private val source: MusicSource,
    private val resolver: StreamResolver,
    private val localAudio: LocalAudioRepository? = null,
) : MusicRepository {
    override suspend fun search(query: String) = source.search(query)
    override suspend fun suggest(query: String) = source.suggest(query, 8)
    override suspend fun completeQuery(query: String) = source.completeQuery(query)
    override suspend fun searchArtists(query: String): AppResult<List<SearchItem.Artist>> =
        when (val result = source.searchFiltered(query, SearchFilter.ARTISTS, 20)) {
            is AppResult.Ok -> AppResult.Ok(result.value.items.filterIsInstance<SearchItem.Artist>())
            is AppResult.Err -> result
        }
    override suspend fun resolveStream(trackId: String): AppResult<StreamInfo> {
        if (!trackId.startsWith(LocalAudioRepository.TRACK_ID_PREFIX)) {
            return resolver.resolve(trackId)
        }
        val fileUri = localAudio?.fileUri(trackId)
            ?: return AppResult.Err("This local audio file is missing or unavailable.")
        val extension = fileUri.substringAfterLast('.', "").substringBefore('?').lowercase()
        val mimeType = when (extension) {
            "mp3" -> "audio/mpeg"
            "m4a", "mp4" -> "audio/mp4"
            "aac" -> "audio/aac"
            "flac" -> "audio/flac"
            "ogg", "opus" -> "audio/ogg"
            "wav" -> "audio/wav"
            "webm" -> "audio/webm"
            else -> null
        }
        return AppResult.Ok(StreamInfo(trackId, fileUri, mimeType))
    }
}

class LibraryRepositoryImpl(
    private val dao: TrackDao,
    private val playlists: PlaylistDao,
) : LibraryRepository {
    override fun observeFavorites(): Flow<List<Track>> =
        dao.favorites().map { it.map(TrackEntity::toDomain) }

    override fun observeFavoriteIds(): Flow<Set<String>> =
        dao.observeFavoriteIds().map { it.toSet() }

    override suspend fun favorites() = observeFavorites().first()

    override suspend fun toggleFavorite(track: Track): Boolean {
        val existing = dao.get(track.id)
        return if (existing == null) {
            dao.insertIgnore(track.toEntity(favorite = true))
            true
        } else {
            val next = !existing.favorite
            dao.setFavorite(track.id, next)
            next
        }
    }
    override suspend fun isFavorite(id: String) = dao.isFavorite(id)
    override suspend fun history(limit: Int) = dao.history(limit).map { it.toDomain() }
    override suspend fun recordPlayed(track: Track) {
        // Preserve the favorite flag but refresh stale metadata on replay.
        val existing = dao.get(track.id)
        val now = System.currentTimeMillis()
        if (existing == null) {
            dao.insertIgnore(track.toEntity(lastPlayedAt = now))
        } else {
            dao.upsert(
                track.toEntity(favorite = existing.favorite, lastPlayedAt = now),
            )
        }
    }

    override fun observePlaylists(): Flow<List<Playlist>> =
        playlists.observePlaylists().map { list ->
            list.map { Playlist(it.playlist.id, it.playlist.name, it.trackCount) }
        }

    override fun observePlaylistTracks(playlistId: Long): Flow<List<Track>> =
        playlists.observeTracks(playlistId).map { list ->
            list.map {
                Track(it.trackId, it.title, it.artist, it.album, it.artworkUrl, it.durationMs)
            }
        }

    override suspend fun createPlaylist(name: String): Long {
        val clean = name.trim().take(80)
        require(clean.isNotEmpty())
        return playlists.createPlaylist(PlaylistEntity(name = clean, createdAt = System.currentTimeMillis()))
    }

    override suspend fun deletePlaylist(id: Long) {
        playlists.deletePlaylist(id)
    }

    override suspend fun addToPlaylist(playlistId: Long, track: Track) {
        playlists.addIfAbsent(
            playlistId = playlistId,
            trackId = track.id,
            title = track.title,
            artist = track.artist,
            album = track.album,
            artworkUrl = track.artworkUrl,
            durationMs = track.durationMs,
        )
    }

    override suspend fun removeFromPlaylist(playlistId: Long, trackId: String) {
        playlists.removeTrack(playlistId, trackId)
    }

    override suspend fun isInPlaylist(playlistId: Long, trackId: String): Boolean =
        playlists.contains(playlistId, trackId) > 0
}
