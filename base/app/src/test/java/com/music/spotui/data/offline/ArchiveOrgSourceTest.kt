package com.music.spotui.data.offline

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArchiveOrgSourceTest {
    @Test fun queryUsesPrimaryArtistAndEscapesQuotes() {
        val q = ArchiveOrgSource.queriesFor("Song \"Live\"", "Artist A, Artist B")
        assertTrue(q.isNotEmpty())
        assertTrue(q.first().contains("title:(\"Song Live\")"))
        assertTrue(q.first().contains("creator:(\"Artist A\")"))
        assertFalse(q.first().contains("\"\""))
        assertEquals("Artist A", ArchiveOrgSource.primaryArtist("Artist A, Artist B"))
        assertEquals("Artist A", ArchiveOrgSource.primaryArtist("Artist A feat. Artist B"))
        assertEquals("Artist A", ArchiveOrgSource.primaryArtist("Artist A ft. Artist B"))
    }

    @Test fun cleanTitleRemovesEditionSuffixesButKeepsRealBrackets() {
        assertEquals("Bohemian Rhapsody", ArchiveOrgSource.cleanTitle("Bohemian Rhapsody (Remastered 2011)"))
        assertEquals("Song", ArchiveOrgSource.cleanTitle("Song - Live at Wembley"))
        assertEquals("(I Can't Get No) Satisfaction", ArchiveOrgSource.cleanTitle("(I Can't Get No) Satisfaction"))
        assertEquals("Song", ArchiveOrgSource.cleanTitle("  Song   [Deluxe Edition] "))
    }

    @Test fun parsesArchiveLengths() {
        assertEquals(245_320L, ArchiveOrgSource.parseLengthMs("245.32"))
        assertEquals(245_000L, ArchiveOrgSource.parseLengthMs("4:05"))
        assertEquals(3_723_000L, ArchiveOrgSource.parseLengthMs("1:02:03"))
        assertNull(ArchiveOrgSource.parseLengthMs(null))
        assertNull(ArchiveOrgSource.parseLengthMs(""))
        assertNull(ArchiveOrgSource.parseLengthMs("null"))
        assertNull(ArchiveOrgSource.parseLengthMs("abc"))
        assertNull(ArchiveOrgSource.parseLengthMs("0"))
    }

    @Test fun readsIdentifiersFromSearchJson() {
        val json = JSONObject(
            """{"response":{"docs":[{"identifier":"item1"},{"identifier":"item2"},{"identifier":"item1"},{"identifier":""}]}}"""
        )
        assertEquals(listOf("item1", "item2"), ArchiveOrgSource.identifiersFromSearch(json, max = 5))
        assertEquals(listOf("item1"), ArchiveOrgSource.identifiersFromSearch(json, max = 1))
        assertEquals(emptyList<String>(), ArchiveOrgSource.identifiersFromSearch(JSONObject("{}")))
    }

    @Test fun selectsAudioFilesMatchingLengthAndEncodesDownloadUrl() {
        val metadata = JSONObject(
            """
            {"files":[
              {"name":"folder/My Song.flac","format":"Flac","length":"200.5","size":"12345"},
              {"name":"folder/My Song.mp3","format":"VBR MP3","length":"3:20","size":"5000"},
              {"name":"folder/My Song.ogg","format":"Ogg Vorbis","length":"200"},
              {"name":"folder/Preview Sample.mp3","format":"VBR MP3","length":"30"},
              {"name":"folder/Other Take.mp3","format":"VBR MP3","length":"4:45"},
              {"name":"__ia_thumb.jpg","format":"JPEG","length":"0"},
              {"name":"folder/Private.mp3","format":"VBR MP3","length":"200","private":true},
              {"name":"folder/No Length.mp3","format":"VBR MP3","size":"4000"}
            ]}
            """.trimIndent()
        )
        val files = ArchiveOrgSource.filesFromMetadata("item-1", metadata, 200_000)
        assertEquals(3, files.size)
        val flac = files.first { it.format == "flac" }
        assertEquals("https://archive.org/download/item-1/folder/My%20Song.flac", flac.url)
        assertEquals("Archive.org", flac.provider)
        assertEquals(12345L, flac.sizeHint)
        assertFalse(flac.isrcMatched)
        assertTrue(flac.lossless)
        assertTrue(files.any { it.format == "mp3" && it.url.orEmpty().endsWith("My%20Song.mp3") })
        assertTrue(files.any { it.format == "mp3" && it.url.orEmpty().endsWith("No%20Length.mp3") })
        assertFalse(files.any { val u = it.url.orEmpty(); u.contains("Preview") || u.contains("Other") || u.contains("Private") || u.contains("thumb") || u.contains(".ogg") })
        // A file whose length is known to match goes before one whose length is unknown.
        assertTrue(files.indexOfFirst { it.url.orEmpty().contains("No%20Length") } == files.lastIndex)
    }

    @Test fun buildsArchiveUrls() {
        assertEquals(
            "https://archive.org/download/my%20id/disc%201/My%20Song.mp3",
            ArchiveOrgSource.downloadUrl("my id", "disc 1/My Song.mp3"),
        )
        assertTrue(ArchiveOrgSource.searchUrl("title:(\"Song\") AND mediatype:audio").contains("advancedsearch.php?"))
        assertTrue(ArchiveOrgSource.metadataUrl("item-1").endsWith("/metadata/item-1"))
    }
}
