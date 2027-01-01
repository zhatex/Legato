package com.music.spotui.data.api

import com.music.spotui.data.entity.SongsModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistGenresTest {
    private fun song(id: String) = SongsModel(
        id = 1, title = "Song", album = "Album", singer = "Artist",
        coverUri = "", url = "spotify:track:$id", spotifyTrackId = id,
    )

    @Test fun groupsSpotifyGenresIntoReadableFilterTags() {
        assertEquals(listOf("Hip Hop", "Beats"), PlaylistGenres.bucketsForGenre("hip hop"))
        assertEquals(listOf("Pop"), PlaylistGenres.bucketsForGenre("dance pop"))
        assertTrue(PlaylistGenres.bucketsForGenre("lo-fi beats").containsAll(listOf("Chill", "Beats")))
        assertTrue(PlaylistGenres.bucketsForGenre("new age").contains("New Age"))
        assertTrue(PlaylistGenres.bucketsForGenre("gospel").contains("Spiritual"))
    }

    @Test fun wholeWordsKeepMoodTagsClean() {
        assertTrue(PlaylistGenres.bucketsForGenre("afrobeats").contains("Afrobeats"))
        assertFalse(PlaylistGenres.bucketsForGenre("afrobeats").contains("Beats"))
        assertFalse(PlaylistGenres.bucketsForGenre("dance pop").contains("Electronic"))
        assertTrue(PlaylistGenres.bucketsForGenre("trap").containsAll(listOf("Hip Hop", "Beats")))
    }

    @Test fun filterMatchesAnyPickedTagOrEverythingWhenNone() {
        val index = PlaylistFilterIndex(
            tagsByTrack = mapOf("t1" to setOf("Pop", "Chill"), "t2" to setOf("Hip Hop")),
            chips = listOf("Pop", "Hip Hop", "Chill"),
        )
        val pop = song("t1")
        val hipHop = song("t2")
        assertTrue(index.matches(pop, emptySet()))
        assertTrue(index.matches(pop, setOf("Pop")))
        assertTrue(index.matches(pop, setOf("Rock", "Chill")))
        assertFalse(index.matches(pop, setOf("Hip Hop")))
        assertTrue(index.matches(hipHop, setOf("Hip Hop")))
        assertFalse(index.matches(hipHop, setOf("Pop")))
        assertFalse(index.matches(song("missing"), setOf("Pop")))
    }
}
