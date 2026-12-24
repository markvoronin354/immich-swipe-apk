package com.markvoronin.immichswipe.feature.swipe.components

import com.markvoronin.immichswipe.core.SwipeAction
import com.markvoronin.immichswipe.domain.model.Asset
import com.markvoronin.immichswipe.feature.swipe.SwipeDecision
import com.markvoronin.immichswipe.feature.swipe.SwipeUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CounterFlightStateTest {

    private val assets = List(6) { Asset(id = "$it", ownerId = "o", fileCreatedAt = "", type = "IMAGE") }
    private val flights = CounterFlightState()

    private fun stateAt(index: Int, decisions: Map<String, SwipeDecision> = emptyMap()) = SwipeUiState(
        assets = assets, currentIndex = index, decisions = decisions, history = decisions.keys.toList()
    )

    private fun ids() = flights.flights.map { it.asset.id }

    @Test
    fun `a photo only counts once it has landed`() {
        flights.onAction(stateAt(0), SwipeAction.DELETE)
        // Not in the state yet, so there is nothing to hold back.
        assertEquals(0, flights.landedCount(HeaderCount.DELETED, 0, emptyMap()))

        val decisions = mapOf("0" to SwipeDecision.DELETE)
        assertEquals(0, flights.landedCount(HeaderCount.DELETED, 1, decisions))
        assertEquals(0, flights.landingsIn(HeaderCount.DELETED))

        flights.land(flights.flights.single())
        assertEquals(1, flights.landedCount(HeaderCount.DELETED, 1, decisions))
        assertEquals(1, flights.landingsIn(HeaderCount.DELETED))
        assertEquals(0, flights.landingsIn(HeaderCount.KEPT))
    }

    @Test
    fun `archive, lock and favorite land in the kept count`() {
        for (action in listOf(SwipeAction.KEEP, SwipeAction.ARCHIVE, SwipeAction.LOCK, SwipeAction.FAVORITE)) {
            assertEquals(HeaderCount.KEPT, action.headerCount)
        }
    }

    @Test
    fun `actions that don't sort the photo start no flight`() {
        for (action in listOf(SwipeAction.UNDO, SwipeAction.DETAILS, SwipeAction.ALBUM, SwipeAction.RATING)) {
            flights.onAction(stateAt(0), action)
        }
        flights.onAction(stateAt(assets.size), SwipeAction.KEEP)
        assertTrue(flights.flights.isEmpty())
    }

    @Test
    fun `at most three photos fly, and a dropped one counts right away`() {
        repeat(4) { flights.onAction(stateAt(it), SwipeAction.KEEP) }
        assertEquals(listOf("1", "2", "3"), ids())

        val decisions = List(4) { "$it" }.associateWith { SwipeDecision.KEEP }
        assertEquals(1, flights.landedCount(HeaderCount.KEPT, 4, decisions))
    }

    @Test
    fun `undo calls back the last photo only`() {
        flights.onAction(stateAt(0), SwipeAction.KEEP)
        flights.onAction(stateAt(1), SwipeAction.DELETE)
        val decisions = linkedMapOf("0" to SwipeDecision.KEEP, "1" to SwipeDecision.DELETE)
        flights.onAction(stateAt(2, decisions), SwipeAction.UNDO)
        assertEquals(listOf("0"), ids())
        assertEquals(0, flights.landedCount(HeaderCount.DELETED, 0, decisions - "1"))
    }

    @Test
    fun `sorting a photo the same way again doesn't lower the count`() {
        val decisions = mapOf("0" to SwipeDecision.ARCHIVE)
        flights.onAction(stateAt(0, decisions), SwipeAction.KEEP)
        assertEquals(1, flights.landedCount(HeaderCount.KEPT, 1, mapOf("0" to SwipeDecision.KEEP)))
    }

    @Test
    fun `a photo called back in the meantime doesn't land`() {
        flights.onAction(stateAt(0), SwipeAction.KEEP)
        val flight = flights.flights.single()
        flights.onAction(stateAt(1, mapOf("0" to SwipeDecision.KEEP)), SwipeAction.UNDO)
        flights.land(flight)
        assertEquals(0, flights.landingsIn(HeaderCount.KEPT))
    }

    @Test
    fun `nothing flies when the setting is off, and the count changes right away`() {
        flights.onAction(stateAt(0).copy(flyingPhotosEnabled = false), SwipeAction.DELETE)
        assertTrue(flights.flights.isEmpty())
        assertEquals(1, flights.landedCount(HeaderCount.DELETED, 1, mapOf("0" to SwipeDecision.DELETE)))
    }

    @Test
    fun `turning the setting off doesn't stop undo from calling a photo back`() {
        flights.onAction(stateAt(0), SwipeAction.KEEP)
        val decisions = mapOf("0" to SwipeDecision.KEEP)
        flights.onAction(stateAt(1, decisions).copy(flyingPhotosEnabled = false), SwipeAction.UNDO)
        assertTrue(flights.flights.isEmpty())
    }

    @Test
    fun `the photo that finishes the album doesn't fly`() {
        flights.onAction(stateAt(5), SwipeAction.KEEP)
        assertTrue(flights.flights.isEmpty())

        // Also when only sorted photos come after it.
        flights.onAction(stateAt(3, mapOf("4" to SwipeDecision.KEEP, "5" to SwipeDecision.DELETE)), SwipeAction.KEEP)
        assertTrue(flights.flights.isEmpty())

        flights.onAction(stateAt(3, mapOf("4" to SwipeDecision.KEEP)), SwipeAction.KEEP)
        assertEquals(listOf("3"), ids())
    }
}
