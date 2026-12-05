package com.howdy.echowave

import com.howdy.echowave.domain.model.SearchItem
import com.howdy.echowave.domain.model.SearchResults
import com.howdy.echowave.domain.model.Track
import com.howdy.echowave.domain.usecase.SearchResultRanker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchResultRankerTest {
    @Test fun `matching card shelf song is selected as top playable result`() {
        val exact = SearchItem.Song(Track("exact", "Dulhe Ka Sehra", "Nusrat Fateh Ali Khan"))
        val loose = SearchItem.Song(Track("loose", "Dhadkan", "Unrelated Singer"))
        val ranked = SearchResultRanker.rank(
            SearchResults(topResult = loose, items = listOf(loose, exact)),
            "Dulhe Ka Sehra",
        )
        assertEquals("exact", (ranked.topResult as SearchItem.Song).track.id)
        assertEquals("exact", ranked.songs.first().id)
    }

    @Test fun `card shelf song remains playable when response has no regular rows`() {
        val card = SearchItem.Song(Track("card-id", "Haule Haule", "Sukhwinder Singh"))
        val ranked = SearchResultRanker.rank(SearchResults(topResult = card), "Haule Haule by Sukhwinder Singh")
        assertEquals("card-id", (ranked.topResult as SearchItem.Song).track.id)
        assertEquals(listOf("card-id"), ranked.songs.map { it.id })
    }

    @Test fun `exact title ranks ahead of album-only match`() {
        val intended = SearchItem.Song(Track("ost", "Dulhe Ka Sehra", "Nusrat"))
        val titleNoise = SearchItem.Song(Track("noise", "Dhadkan", "Other Singer"))
        val album = SearchItem.Album("ost-album", "Dhadkan Original Motion Picture Soundtrack", "Nadeem", null)
        val ranked = SearchResultRanker.rank(
            SearchResults(items = listOf(intended, titleNoise, album)),
            "Dhadkan",
        )
        assertEquals("noise", ranked.songs.first().id)
        assertTrue(ranked.topResult is SearchItem.Song)
        assertEquals("noise", (ranked.topResult as SearchItem.Song).track.id)
    }

    @Test fun `movie soundtrack artwork identifies tracks when album metadata is absent`() {
        val soundtrackCover = "https://img.test/dhadkan.jpg=w544-h544"
        val album = SearchItem.Album(
            "dhadkan-ost", "Dhadkan Original Motion Picture Soundtrack", "Nadeem", soundtrackCover,
        )
        val unrelated = SearchItem.Song(Track("wrong", "Agar Dil Kahe", "Sonu Nigam", artworkUrl = "https://img.test/other.jpg"))
        val original = SearchItem.Song(Track("right", "Dulhe Ka Sehra", "Nusrat", artworkUrl = "https://img.test/dhadkan.jpg=w120-h120"))
        val ranked = SearchResultRanker.rank(SearchResults(items = listOf(unrelated, original, album)), "Dhadkan")
        assertEquals(listOf("right", "wrong"), ranked.songs.map { it.id })
        assertEquals("right", (ranked.topResult as SearchItem.Song).track.id)
    }

    @Test fun `explicit artist in query promotes matching recording`() {
        val wrong = SearchItem.Song(Track("wrong", "Haule Haule", "Other Singer"))
        val right = SearchItem.Song(Track("right", "Haule Haule", "Sukhwinder Singh"))
        val ranked = SearchResultRanker.rank(
            SearchResults(items = listOf(wrong, right)),
            "Haule Haule by Sukhwinder Singh",
        )
        assertEquals("right", (ranked.topResult as SearchItem.Song).track.id)
    }

    @Test fun `trailing artist suffix selects matching title artist recording`() {
        val wrong = SearchItem.Song(Track("wrong", "Teri Meri Kahani", "Other Singer"))
        val intended = SearchItem.Song(Track("intended", "Teri Meri Kahani", "Arijit Singh", "Gabbar Is Back"))
        val ranked = SearchResultRanker.rank(
            SearchResults(items = listOf(wrong, intended)),
            "Teri Meri Kahani Arijit Singh",
        )
        assertEquals("intended", ranked.songs.first().id)
    }

    @Test fun `exact artist plus film title ranks requested recording first`() {
        val unrelated = SearchItem.Song(Track("other", "Teri Meri Kahani", "Other Singer", "Album X"))
        val intended = SearchItem.Song(Track("gabbar", "Teri Meri Kahani", "Arijit Singh", "Gabbar Is Back"))
        val ranked = SearchResultRanker.rank(
            SearchResults(items = listOf(unrelated, intended)),
            "Teri Meri Kahani by Arijit Singh",
        )
        assertEquals("gabbar", ranked.songs.first().id)
    }

    @Test fun `romanized long vowel spelling favors cataloged film recording`() {
        val sameTitle = SearchItem.Song(Track("same-title", "Teri Meri Kahani", "Other Singer", "Singles"))
        val filmRecording = SearchItem.Song(Track("gabbar", "Teri Meri Kahaani", "Arijit Singh", "Gabbar Is Back"))
        val ranked = SearchResultRanker.rank(
            SearchResults(items = listOf(sameTitle, filmRecording)),
            "Teri Meri Kahani",
        )
        assertEquals("gabbar", ranked.songs.first().id)
    }

    @Test fun `same metadata from distinct provider IDs remains distinct`() {
        val first = Track("yt-1", "Teri Meri Kahani", "Arijit Singh", "Gabbar Is Back", source = "ytm")
        val second = first.copy(id = "yt-2")
        val ranked = SearchResultRanker.rank(
            SearchResults(items = listOf(first, second).map(SearchItem::Song)), "Teri Meri Kahani",
        )
        assertEquals(listOf("yt-1", "yt-2"), ranked.songs.map { it.id })
    }

    @Test fun `unrelated playable card is not promoted as top result`() {
        val unrelated = SearchItem.Song(Track("unrelated", "Agar Dil Kahe", "Sonu Nigam"))
        val ranked = SearchResultRanker.rank(SearchResults(topResult = unrelated, items = listOf(unrelated)), "Dhadkan")
        assertEquals(null, ranked.topResult)
    }

    @Test fun `exact title and artist wins and playing status adds no bonus`() {
        val exact = Track("playing", "Believer", "Imagine Dragons")
        val wrongArtist = Track("wrong", "Believer", "Cover Artist")
        val ranked = SearchResultRanker.rank(
            SearchResults(items = listOf(wrongArtist, exact).map(SearchItem::Song)),
            "Believer by Imagine Dragons", currentTrack = exact,
        )
        assertEquals(listOf("playing", "wrong"), ranked.songs.map { it.id })
    }

    @Test fun `live and remix remain distinct and unrequested versions rank below original`() {
        val original = Track("studio", "Believer", "Imagine Dragons")
        val live = Track("live", "Believer (Live)", "Imagine Dragons")
        val remix = Track("remix", "Believer Remix", "Imagine Dragons")
        val ranked = SearchResultRanker.rank(
            SearchResults(items = listOf(live, remix, original).map(SearchItem::Song)), "Believer",
        )
        assertEquals(listOf("studio", "live", "remix"), ranked.songs.map { it.id })
    }

    @Test fun `same title by different artists uses requested artist`() {
        val first = Track("one", "Agar Tum Saath Ho", "Alka Yagnik")
        val second = Track("two", "Agar Tum Saath Ho", "Arijit Singh")
        val ranked = SearchResultRanker.rank(
            SearchResults(items = listOf(first, second).map(SearchItem::Song)),
            "Agar Tum Saath Ho by Arijit Singh",
        )
        assertEquals("two", ranked.songs.first().id)
    }

    @Test fun `official from film title remains an exact title candidate`() {
        val unrelatedRecording = SearchItem.Song(Track("other", "Kesariya", "ReaLL AMIGOS"))
        val filmRecording = SearchItem.Song(Track("film", "Kesariya (From \"Brahmastra\")", "Arijit Singh"))
        val ranked = SearchResultRanker.rank(
            SearchResults(items = listOf(unrelatedRecording, filmRecording)),
            "Kesariya",
        )
        assertEquals("film", ranked.songs.first().id)
    }

    @Test fun `explicit artist outranks exact title with conflicting artist`() {
        val wrongArtist = Track("wrong", "Kesariya", "Muhammed Murshid")
        val intended = Track("right", "Kesariya From Brahmastra", "Arijit Singh")
        val ranked = SearchResultRanker.rank(
            SearchResults(items = listOf(wrongArtist, intended).map(SearchItem::Song)),
            "Kesariya by Arijit Singh",
        )
        assertEquals("right", ranked.songs.first().id)
    }

    @Test fun `duplicate stable track identity is removed while versions remain`() {
        val original = Track("same", "Believer", "Imagine Dragons")
        val duplicate = original.copy(title = "Believer Official Audio")
        val live = Track("live", "Believer Live", "Imagine Dragons")
        val ranked = SearchResultRanker.rank(
            SearchResults(items = listOf(original, duplicate, live).map(SearchItem::Song)), "Believer",
        )
        assertEquals(2, ranked.songs.size)
        assertEquals(setOf("same", "live"), ranked.songs.map { it.id }.toSet())
    }
}
