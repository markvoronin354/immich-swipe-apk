package com.markvoronin.immichswipe.feature.home.components

import androidx.compose.ui.unit.dp
import com.markvoronin.immichswipe.domain.model.Album
import com.markvoronin.immichswipe.feature.home.AlbumStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class AlbumSectionsTest {

    private fun albums(count: Int) = List(count) {
        Album(id = "a$it", albumName = "a$it", assetCount = 1, albumThumbnailAssetId = null)
    }

    private fun rowStarts(sectionSizes: List<Int>, itemCount: Int) =
        (0 until itemCount).map { gridRowStart(it, sectionSizes, columns = 3) }

    @Test
    fun `section sizes follow the order on screen`() {
        val grouped = mapOf(
            AlbumStatus.COMPLETED to albums(4),
            AlbumStatus.NOT_STARTED to albums(3),
            AlbumStatus.IN_PROGRESS to albums(2),
            AlbumStatus.VIRTUAL to albums(1)
        )
        assertEquals(listOf(1, 2, 3, 4), albumSectionSizes(grouped, emptySet()))
    }

    @Test
    fun `a collapsed section keeps its header and an empty one has none`() {
        val grouped = mapOf(
            AlbumStatus.VIRTUAL to albums(3),
            AlbumStatus.IN_PROGRESS to emptyList(),
            AlbumStatus.NOT_STARTED to albums(5)
        )
        assertEquals(listOf(3, 0), albumSectionSizes(grouped, setOf(AlbumStatus.NOT_STARTED)))
    }

    @Test
    fun `albums map to the first one on their row`() {
        // Header 0, albums 1 to 7.
        assertEquals(listOf(0, 1, 1, 1, 4, 4, 4, 7), rowStarts(listOf(7), itemCount = 8))
    }

    @Test
    fun `rows start over in each section`() {
        // Header 0, albums 1 to 4, header 5, albums 6 to 9.
        assertEquals(listOf(0, 1, 1, 1, 4, 5, 6, 6, 6, 9), rowStarts(listOf(4, 4), itemCount = 10))
    }

    @Test
    fun `collapsed sections only take up their header`() {
        // Headers 0, 1 and 2, albums 3 to 6.
        assertEquals(listOf(0, 1, 2, 3, 3, 3, 6), rowStarts(listOf(0, 0, 4), itemCount = 7))
    }

    @Test
    fun `an index past the end is left alone`() {
        assertEquals(12, gridRowStart(12, listOf(4), columns = 3))
        assertEquals(0, gridRowStart(0, emptyList(), columns = 3))
    }

    @Test
    fun `covers stack in screen order across sections`() {
        val orders = listOf(
            albumCoverOrder(AlbumStatus.VIRTUAL, 0),
            albumCoverOrder(AlbumStatus.VIRTUAL, 1),
            albumCoverOrder(AlbumStatus.IN_PROGRESS, 0),
            albumCoverOrder(AlbumStatus.NOT_STARTED, 0),
            albumCoverOrder(AlbumStatus.COMPLETED, 0)
        )
        assertEquals(orders.distinct().sorted(), orders)
        // Compose draws a shared element with z-index 0 below all others.
        assertEquals(1, orders.first())
    }

    @Test
    fun `grid tiles share the width left after padding and spacing`() {
        assertEquals(104f, albumGridTileWidth(360.dp).value, 0.01f)
    }

    @Test
    fun `rows past the edge of the list continue at the same height`() {
        // The list shows rows 3 to 5, from -20 to 280.
        fun top(index: Int) = estimateRowTop(index, firstIndex = 3, firstTop = -20, lastIndex = 5, lastBottom = 280, rowHeight = 100)
        assertEquals(listOf(-220, -120), listOf(1, 2).map(::top))
        assertEquals(listOf(280, 380), listOf(6, 7).map(::top))
    }
}
