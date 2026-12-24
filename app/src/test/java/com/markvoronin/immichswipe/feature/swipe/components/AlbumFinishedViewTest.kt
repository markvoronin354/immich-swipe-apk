package com.markvoronin.immichswipe.feature.swipe.components

import com.markvoronin.immichswipe.domain.model.Asset
import com.markvoronin.immichswipe.domain.model.ExifInfo
import com.markvoronin.immichswipe.feature.swipe.SwipeDecision
import com.markvoronin.immichswipe.feature.swipe.SwipeUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlbumFinishedViewTest {

    private fun asset(id: Int, size: Long? = 100, locked: Boolean = false) = Asset(
        id = "$id", ownerId = "o", fileCreatedAt = "", type = "IMAGE",
        isLocked = locked, exifInfo = ExifInfo(fileSizeInBytes = size)
    )

    private fun decide(assets: List<Asset>, decision: (Int) -> SwipeDecision) =
        assets.associate { it.id to decision(it.id.toInt()) }

    private fun ids(assets: List<Asset>, decisions: Map<String, SwipeDecision>) =
        finishedAlbumPhotos(assets, decisions).map { it.id.toInt() }

    @Test
    fun `the photos are spread over the whole album`() {
        val assets = List(101) { asset(it) }
        assertEquals(listOf(0, 25, 50, 75, 100), ids(assets, decide(assets) { SwipeDecision.KEEP }))
    }

    @Test
    fun `a small album shows every kept photo once`() {
        val assets = List(3) { asset(it) }
        assertEquals(listOf(0, 1, 2), ids(assets, decide(assets) { SwipeDecision.ARCHIVE }))
    }

    @Test
    fun `deleted photos only show when nothing was kept`() {
        val assets = List(4) { asset(it) }
        assertEquals(listOf(2), ids(assets, decide(assets) { if (it == 2) SwipeDecision.KEEP else SwipeDecision.DELETE }))
        assertEquals(listOf(0, 1, 2, 3), ids(assets, decide(assets) { SwipeDecision.DELETE }))
    }

    @Test
    fun `locked photos never show`() {
        val assets = listOf(asset(0), asset(1, locked = true), asset(2))
        assertEquals(listOf(2), ids(assets, decide(assets) { if (it == 0) SwipeDecision.LOCK else SwipeDecision.KEEP }))
        assertTrue(ids(assets, decide(assets) { SwipeDecision.LOCK }).isEmpty())
    }

    @Test
    fun `the freed size is estimated only while a deleted photo has no known size`() {
        val assets = listOf(asset(0, size = 100), asset(1, size = null))
        val state = SwipeUiState(assets = assets, remoteTotalCount = 2)

        assertTrue(state.copy(decisions = decide(assets) { SwipeDecision.DELETE }).isDeletedSizeEstimated)
        assertFalse(
            state.copy(
                decisions = decide(assets) { if (it == 0) SwipeDecision.DELETE else SwipeDecision.KEEP }
            ).isDeletedSizeEstimated
        )
    }
}
