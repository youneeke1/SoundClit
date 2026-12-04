package com.scd.android

import org.junit.Assert.*
import org.junit.Test

class OwnedPlaylistPaginationTest {
    @Test fun fullPageContinuesEvenWhenHasMoreFlagIsMissing() {
        val page = PagedPlaylists(
            collection = (1..50).map { Playlist("soundcloud:playlists:$it") },
            page_size = 50,
        )
        assertTrue(page.hasMorePages)
        assertFalse(page.complete)
    }

    @Test fun cursorKeepsPaginationAliveWhenHasMoreIsFalse() {
        val page = PagedPlaylists(
            collection = listOf(Playlist("soundcloud:playlists:1", sharing = "private")),
            has_more = false,
            next_href = "https://api.soundcloud.com/playlists?cursor=next",
        )
        assertTrue(page.hasMorePages)
        assertFalse(page.complete)
        assertEquals("private", page.collection.single().sharing)
    }

    @Test fun terminalPageCanBeMarkedComplete() {
        val page = PagedPlaylists(
            collection = listOf(Playlist("soundcloud:playlists:1", sharing = "private")),
            page_size = 50,
            has_more = false,
        )
        assertFalse(page.hasMorePages)
        assertTrue(page.complete)
    }
}
