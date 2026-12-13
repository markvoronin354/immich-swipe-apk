package com.markvoronin.immichswipe.navigation

import com.markvoronin.immichswipe.domain.model.Album
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeepLinkHandlerTest {

    private fun parse(uri: String?) = DeepLinkHandler.parseUri(uri)

    @Test
    fun `a swipe or album link opens that album`() {
        assertEquals(NavKey.Swipe("abc-123"), parse("immichswipe://swipe/abc-123"))
        assertEquals(NavKey.Swipe("abc-123"), parse("immichswipe://album/abc-123"))
    }

    @Test
    fun `the album id can be a query parameter`() {
        assertEquals(NavKey.Swipe("abc-123"), parse("immichswipe://swipe?id=abc-123"))
        assertEquals(NavKey.Swipe("abc-123"), parse("immichswipe://album?x=1&id=abc-123"))
    }

    @Test
    fun `the path wins over the query parameter`() {
        assertEquals(NavKey.Swipe("from-path"), parse("immichswipe://swipe/from-path?id=from-query"))
    }

    @Test
    fun `a swipe link without an album opens all photos`() {
        assertEquals(NavKey.Swipe(Album.VIRTUAL_ALL_ID), parse("immichswipe://swipe"))
        assertEquals(NavKey.Swipe(Album.VIRTUAL_ALL_ID), parse("immichswipe://swipe/"))
    }

    @Test
    fun `short names open the virtual albums`() {
        assertEquals(NavKey.Swipe(Album.VIRTUAL_ALL_ID), parse("immichswipe://swipe/all"))
        assertEquals(NavKey.Swipe(Album.VIRTUAL_ALL_ID), parse("immichswipe://swipe/virtual-all"))
        assertEquals(NavKey.Swipe(Album.VIRTUAL_ALL_ID), parse("immichswipe://swipe/virtual_all"))
        assertEquals(NavKey.Swipe(Album.VIRTUAL_ORPHANS_ID), parse("immichswipe://swipe/orphans"))
        assertEquals(NavKey.Swipe(Album.VIRTUAL_ORPHANS_ID), parse("immichswipe://swipe/virtual-orphans"))
        assertEquals(NavKey.Swipe(Album.VIRTUAL_DUPLICATES_ID), parse("immichswipe://swipe/duplicates"))
        assertEquals(NavKey.Swipe(Album.VIRTUAL_DUPLICATES_ID), parse("immichswipe://swipe/virtual-duplicates"))
    }

    @Test
    fun `screens without arguments`() {
        assertEquals(NavKey.Duplicates, parse("immichswipe://duplicates"))
        assertEquals(NavKey.Settings, parse("immichswipe://settings"))
        assertEquals(NavKey.Home, parse("immichswipe://home"))
    }

    @Test
    fun `home links can point at a screen below them`() {
        assertEquals(NavKey.Swipe("abc"), parse("immichswipe://home/swipe/abc"))
        assertEquals(NavKey.Swipe("abc"), parse("immichswipe://home/album/abc"))
        assertEquals(NavKey.Swipe(Album.VIRTUAL_ALL_ID), parse("immichswipe://home/swipe"))
        assertEquals(NavKey.Duplicates, parse("immichswipe://home/duplicates"))
        assertEquals(NavKey.Settings, parse("immichswipe://home/settings"))
        assertEquals(NavKey.Home, parse("immichswipe://home/something-else"))
    }

    @Test
    fun `web links with a known host are read the same way`() {
        assertEquals(NavKey.Duplicates, parse("https://duplicates"))
        assertEquals(NavKey.Swipe("abc"), parse("http://swipe/abc"))
    }

    @Test
    fun `an unknown host is ignored`() {
        assertNull(parse("immichswipe://nowhere"))
        assertNull(parse("immichswipe://nowhere/swipe/abc"))
    }

    @Test
    fun `other schemes are ignored`() {
        assertNull(parse("ftp://swipe/abc"))
        assertNull(parse("content://settings"))
        assertNull(parse("file:///swipe/abc"))
    }

    @Test
    fun `blank or broken input is ignored`() {
        assertNull(parse(null))
        assertNull(parse(""))
        assertNull(parse("   "))
        assertNull(parse("not a uri at all"))
        assertNull(parse("immichswipe:swipe"))
        assertNull(parse("/swipe/abc"))
    }
}
