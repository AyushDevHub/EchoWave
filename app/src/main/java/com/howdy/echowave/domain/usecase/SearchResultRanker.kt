package com.howdy.echowave.domain.usecase

import com.howdy.echowave.core.common.TextMatch
import com.howdy.echowave.domain.model.SearchItem
import com.howdy.echowave.domain.model.SearchResults
import com.howdy.echowave.domain.model.Track
import com.howdy.echowave.domain.model.stableId

/** Pure ranking policy. Provider parsing and stream resolution remain outside this class. */
object SearchResultRanker {

    fun rank(
        results: SearchResults,
        query: String,
        currentTrack: Track? = null,
    ): SearchResults {
        if (query.isBlank()) return results
        val inferredIntent = inferIntentFromCandidates(query, results.items)
        val sourceItems = results.items.toMutableList().apply {
            val top = results.topResult
            if (top != null && none { it.stableId() == top.stableId() }) add(top)
        }
        if (sourceItems.isEmpty()) return results.copy(items = sourceItems)
        val parsed = SearchQuery.parse(query)
        val intent = if (parsed.artist == null && inferredIntent != null) {
            SearchQuery(inferredIntent.first, inferredIntent.second)
        } else parsed
        val titleQuery = intent.title
        val deduped = LinkedHashMap<String, SearchItem>()
        sourceItems.forEach { item ->
            val key = when (item) {
                is SearchItem.Song -> "song:${item.track.source}:${item.track.id}"
                else -> item.stableId()
            }
            deduped.putIfAbsent(key, item)
        }
        val uniqueItems = deduped.values.toList()

        val matchingMovieAlbums = uniqueItems.filterIsInstance<SearchItem.Album>()
            .filter { queryMatchesTitle(it.title, titleQuery) }
        val matchingMovieAlbum = matchingMovieAlbums.isNotEmpty()
        val songs = uniqueItems.filterIsInstance<SearchItem.Song>().map { it.track }
        val movieAlbumArtwork = matchingMovieAlbums.mapNotNull { artworkKey(it.artworkUrl) }.toSet()
        fun isMovieTrack(track: Track): Boolean =
            track.album?.let { queryMatchesTitle(it, titleQuery) } == true ||
                artworkKey(track.artworkUrl)?.let { it in movieAlbumArtwork } == true
        val rankedSongs = if (songs.isEmpty()) emptyList() else songs.withIndex().sortedWith(
            compareByDescending<IndexedValue<Track>> {
                scoreTrack(
                    it.value, titleQuery, intent.artist.orEmpty(), currentTrack,
                    rawQuery = query,
                    hasMovieAlbumMatch = matchingMovieAlbum && isMovieTrack(it.value),
                )
            }.thenBy { it.index },
        ).map { it.value }

        val songIterator = rankedSongs.iterator()
        val items = uniqueItems.map { item ->
            if (item is SearchItem.Song) SearchItem.Song(songIterator.next()) else item
        }
        val top = if (matchingMovieAlbum) {
            val related = rankedSongs.firstOrNull(::isMovieTrack)
            val titleMatch = rankedSongs.firstOrNull {
                TextMatch.similarity(it.title, titleQuery) >= 50 &&
                    TextMatch.similarity(it.title, titleQuery) < 85
            }
            val matchedAlbum = matchingMovieAlbums.firstOrNull()
            (rankedSongs.firstOrNull()?.takeIf { isMovieTrack(it) || TextMatch.similarity(it.title, titleQuery) > 0 }
                ?: related ?: titleMatch)?.let(SearchItem::Song)
                ?: matchedAlbum ?: results.topResult
        } else {
            val playable = items.mapNotNull { item ->
                when (item) {
                    is SearchItem.Song -> item
                    is SearchItem.Video -> item
                    is SearchItem.Episode -> item
                    else -> null
                }
            }
            val scored = playable.map { item ->
                    val track = when (item) {
                        is SearchItem.Song -> item.track
                        is SearchItem.Video -> item.track
                        is SearchItem.Episode -> item.track
                        else -> error("unreachable")
                    }
                    item to scoreTrack(
                        track, titleQuery, intent.artist.orEmpty(), currentTrack,
                        hasMovieAlbumMatch = matchingMovieAlbum && isMovieTrack(track), rawQuery = query,
                    )
                }
            val best = scored.maxWithOrNull(
                compareBy<Pair<SearchItem, Int>> { it.second }
                    .thenBy { if (it.first is SearchItem.Song) 1 else 0 },
            )?.first
            val bestTrack = best?.let { item ->
                when (item) {
                    is SearchItem.Song -> item.track
                    is SearchItem.Video -> item.track
                    is SearchItem.Episode -> item.track
                    else -> error("unreachable")
                }
            }
            val bestScore = scored.maxOfOrNull { it.second } ?: 0
            if (best != null && bestScore > 0) {
                best
            } else {
                when (results.topResult) {
                    is SearchItem.Album, is SearchItem.Artist, is SearchItem.Playlist -> results.topResult
                    else -> null
                }
            }
        }
        return results.copy(topResult = top, items = items)
    }

    private fun inferIntentFromCandidates(query: String, items: List<SearchItem>): Pair<String, String>? {
        val normalized = TextMatch.normalize(query)
        if (normalized.isBlank()) return null
        val tracks = items.mapNotNull { item ->
            when (item) {
                is SearchItem.Song -> item.track
                is SearchItem.Video -> item.track
                else -> null
            }
        }
        return tracks.asSequence()
            .map { it.artist }
            .filter(String::isNotBlank)
            .distinctBy(TextMatch::normalize)
            .mapNotNull { artist ->
                val normalizedArtist = TextMatch.normalize(artist)
                if (normalized.endsWith(" $normalizedArtist")) {
                    val title = normalized.removeSuffix(" $normalizedArtist").trim()
                    if (title.isNotBlank()) title to artist else null
                } else null
            }
            .maxByOrNull { it.second.length }
    }

    private fun scoreTrack(
        track: Track,
        titleQuery: String,
        artistQuery: String,
        currentTrack: Track?,
        hasMovieAlbumMatch: Boolean = false,
        rawQuery: String,
    ): Int {
        val inferred = inferArtistSuffix(rawQuery, track)
        val effectiveTitle = inferred?.first ?: titleQuery
        val effectiveArtist = artistQuery.ifBlank { inferred?.second.orEmpty() }
        val explicitArtistMismatch = artistQuery.isNotBlank() &&
            TextMatch.similarity(track.artist, artistQuery) < 45
        val titleSimilarity = TextMatch.similarity(track.title, effectiveTitle)
        val artistSimilarity = if (effectiveArtist.isBlank()) 0 else TextMatch.similarity(track.artist, effectiveArtist)
        val exactTitle = TextMatch.normalize(track.title) == TextMatch.normalize(effectiveTitle)
        val romanizedTitleEquivalent = !exactTitle && track.album != null &&
            TextMatch.romanizedVowelKey(track.title) == TextMatch.romanizedVowelKey(effectiveTitle)
        val canonicalTitle = TextMatch.normalize(TextMatch.baseTitle(track.title))
        val canonicalQueryTitle = TextMatch.normalize(TextMatch.baseTitle(effectiveTitle))
        val hasFilmAttribution = Regex("(?i)[(\\[]\\s*from\\s+").containsMatchIn(track.title)
        val exactReleaseTitle = hasFilmAttribution && !exactTitle &&
            canonicalTitle.isNotBlank() && canonicalTitle == canonicalQueryTitle
        val exactArtist = effectiveArtist.isNotBlank() && TextMatch.normalize(track.artist) == TextMatch.normalize(effectiveArtist)
        // Relevance tiers are separated by large score bands so album matches,
        // provider popularity, and current playback cannot outweigh an exact hit.
        val albumSimilarity = track.album?.let { TextMatch.similarity(it, titleQuery) } ?: 0
        val queryTokens = TextMatch.tokens(effectiveTitle)
        val titleTokens = TextMatch.tokens(track.title)
        val tokenCoverage = if (queryTokens.isEmpty()) 0
            else (100 * queryTokens.intersect(titleTokens).size) / queryTokens.size
        val tier = when {
            exactTitle && exactArtist -> 1_000_000
            romanizedTitleEquivalent && exactArtist -> 1_000_000
            romanizedTitleEquivalent -> 810_000
            exactTitle && !explicitArtistMismatch -> 800_000
            exactReleaseTitle && !explicitArtistMismatch -> 810_000
            titleSimilarity >= 85 && !explicitArtistMismatch -> 600_000
            albumSimilarity >= 85 || track.album?.let { queryMatchesTitle(it, titleQuery) } == true || hasMovieAlbumMatch -> 400_000
            titleSimilarity >= 50 && artistSimilarity >= 50 -> 200_000
            else -> 0
        }
        val completeness = (if (track.album.isNullOrBlank()) 0 else 3) +
            (if (track.artworkUrl.isNullOrBlank()) 0 else 2) + (if (track.durationMs == null) 0 else 1)
        // Explainable secondary factors stay well below relevance tiers.
        var score = tier + titleSimilarity * 10 + artistSimilarity * 3 + tokenCoverage * 2 +
            albumSimilarity + completeness
        val wantedVariants = TextMatch.tokens(effectiveTitle).intersect(TextMatch.VARIANT_WORDS)
        val resultVariants = TextMatch.tokens(track.title).intersect(TextMatch.VARIANT_WORDS)
        // Preserve version distinction; an unrequested live/remix/etc result
        // ranks below a compatible original while still remaining in results.
        score -= ((resultVariants - wantedVariants).size * 2_000)
        // Current playback is metadata evidence only; it never gets a special rank bonus.
        if (explicitArtistMismatch) score -= 300_000
        return score
    }

    /** Detect a complete trailing artist name only when provider metadata confirms it. */
    private fun inferArtistSuffix(rawQuery: String, track: Track): Pair<String, String>? {
        val normalizedRaw = rawQuery.trim()
        val match = Regex("(?i)^(.+?)\\s+(?:by|-)\\s+(.+)$").matchEntire(normalizedRaw)
        val query = TextMatch.normalize(match?.groupValues?.get(1) ?: normalizedRaw)
        val artist = TextMatch.normalize(track.artist)
        if (query.isBlank() || artist.isBlank() || query == artist || !query.endsWith(" $artist")) return null
        val title = query.removeSuffix(" $artist").trim()
        if (title.isBlank()) return null
        return title to track.artist
    }

    private fun artworkKey(url: String?): String? {
        if (url == null) return null
        val noParams = url.substringBefore('?')
        val stripped = noParams
            .replace(Regex("=w\\d+(-h\\d+)?$"), "")
            .replace(Regex("=s\\d+$"), "")
        return stripped.trimEnd('=').takeIf(String::isNotBlank)
    }
}
