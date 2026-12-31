package com.markvoronin.immichswipe.feature.swipe

import android.app.PendingIntent
import android.net.Uri
import com.markvoronin.immichswipe.core.ButtonPositions
import com.markvoronin.immichswipe.core.ButtonVisibility
import com.markvoronin.immichswipe.core.ConnectionStatus
import com.markvoronin.immichswipe.core.IconPosition
import com.markvoronin.immichswipe.core.PlaybackBehavior
import com.markvoronin.immichswipe.core.SessionConfig
import com.markvoronin.immichswipe.core.SessionManager
import com.markvoronin.immichswipe.core.SortCategory
import com.markvoronin.immichswipe.core.SortOrder
import com.markvoronin.immichswipe.core.SwipeAction
import com.markvoronin.immichswipe.core.SwipeBehavior
import com.markvoronin.immichswipe.core.SwipeSettings
import com.markvoronin.immichswipe.data.local.entity.SwipeDecisionEntity
import com.markvoronin.immichswipe.data.repository.AlbumRepository
import com.markvoronin.immichswipe.data.repository.AssetBatch
import com.markvoronin.immichswipe.data.repository.AssetRepository
import com.markvoronin.immichswipe.data.repository.LocalDeleteRequest
import com.markvoronin.immichswipe.data.repository.LocalMediaRepository
import com.markvoronin.immichswipe.data.repository.SessionRepository
import com.markvoronin.immichswipe.data.repository.SwipeDecisionRepository
import com.markvoronin.immichswipe.domain.model.Album
import com.markvoronin.immichswipe.domain.model.AlbumMember
import com.markvoronin.immichswipe.domain.model.AlbumUser
import com.markvoronin.immichswipe.domain.model.Asset
import com.markvoronin.immichswipe.domain.model.ExifInfo
import com.markvoronin.immichswipe.domain.usecase.ApplySwipeDecisionsUseCase
import com.markvoronin.immichswipe.domain.usecase.ApplySwipeDecisionsUseCase.ApplyResult
import com.markvoronin.immichswipe.testutil.FakeOtherOwners
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class SwipeViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()

    private fun asset(id: String, size: Long = 100) = Asset(
        id = id, ownerId = "o", fileCreatedAt = "2024-01-01T00:00:00Z", type = "IMAGE",
        exifInfo = ExifInfo(fileSizeInBytes = size)
    )

    private val a1 = asset("a1", 100)
    private val a2 = asset("a2", 200)
    private val a3 = asset("a3", 300)
    private val a4 = asset("a4", 400)
    private var assets = listOf(a1, a2, a3, a4)

    private val album = Album(id = "album", albumName = "Trip", assetCount = 4, albumThumbnailAssetId = null)

    private val sessionConfig = MutableStateFlow<SessionConfig?>(SessionConfig("https://photos.example.com", "key", "u1"))
    private val swipeSettings = MutableStateFlow(settings())
    private val sortOrder = MutableStateFlow(SortOrder.CHRONOLOGICAL_DESC)
    private val includeArchived = MutableStateFlow(false)
    private val recentAlbumIds = MutableStateFlow<List<String>>(emptyList())
    private val storedDecisions = MutableStateFlow<List<SwipeDecisionEntity>>(emptyList())

    private val assetRepository = mockk<AssetRepository>(relaxed = true) {
        // The view model also loads once before an album is chosen; that load stays empty.
        every { getAssetsByAlbum(any(), any(), any(), any(), any()) } answers {
            if (firstArg<String>() == "album") flowOf(AssetBatch(assets = assets, total = assets.size))
            else flowOf(AssetBatch(assets = emptyList(), total = 0))
        }
        every { applySort(any(), any(), any()) } answers { firstArg() }
        coEvery { getAssetDetail(any()) } answers { assets.first { it.id == firstArg<String>() } }
    }
    private val sessionRepository = mockk<SessionRepository>(relaxed = true) {
        every { sessionConfig } returns this@SwipeViewModelTest.sessionConfig
        every { swipeSettings } returns this@SwipeViewModelTest.swipeSettings
        every { sortOrder } returns this@SwipeViewModelTest.sortOrder
        every { includeArchived } returns this@SwipeViewModelTest.includeArchived
        every { recentAlbumIds } returns this@SwipeViewModelTest.recentAlbumIds
    }
    private val swipeDecisionRepository = mockk<SwipeDecisionRepository>(relaxed = true) {
        every { getDecisionsForAlbum(any(), "u1") } returns storedDecisions
    }
    private val albumRepository = mockk<AlbumRepository>(relaxed = true)
    private val sessionManager = mockk<SessionManager>(relaxed = true) {
        every { this@mockk.sessionConfig } returns this@SwipeViewModelTest.sessionConfig
        every { connectionStatus } returns MutableStateFlow(ConnectionStatus())
    }
    private val otherOwners = FakeOtherOwners(emptyMap())
    private val applyUseCase = mockk<ApplySwipeDecisionsUseCase>()
    private val localMediaRepository = mockk<LocalMediaRepository>(relaxed = true)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun settings(
        autoNextOnFavorite: Boolean = false,
        syncLocalDeletion: Boolean = false,
        trashLocalDeletion: Boolean = true,
        order: SortOrder = SortOrder.CHRONOLOGICAL_DESC
    ) = SwipeSettings(
        positions = ButtonPositions(
            IconPosition.TOP_RIGHT, IconPosition.BOTTOM_LEFT, IconPosition.TOP_LEFT,
            IconPosition.BOTTOM_RIGHT, IconPosition.BOTTOM_LEFT, IconPosition.BOTTOM_RIGHT, IconPosition.BOTTOM_LEFT
        ),
        visibility = ButtonVisibility(
            fullscreen = true, immich = false, rotation = true, mute = false, download = true,
            share = true, fullSize = false, favorite = true, lock = false, archive = true, swipeButtons = false
        ),
        behavior = SwipeBehavior(
            PlaybackBehavior.PAUSE_OTHERS, autoNextOnFavorite, syncLocalDeletion, trashLocalDeletion, order, tapToSwipe = false, keepFullResolution = false
        )
    )

    private fun entity(id: String, decision: String, synced: Boolean = false, size: Long? = null) =
        SwipeDecisionEntity(
            assetId = id, albumId = album.id, userId = "u1", decision = decision,
            fileSize = size, isSynced = synced
        )

    /**
     * The sorting runs on a background dispatcher, so the screen is only ready after a short wait.
     * Waiting for loading and fetching to both end means the last refresh has been applied.
     */
    private fun SwipeViewModel.await(predicate: (SwipeUiState) -> Boolean): SwipeUiState =
        runBlocking { withTimeout(5_000.milliseconds) { uiState.first(predicate) } }

    private fun openAlbum(expectedAssets: Int = assets.size): SwipeViewModel {
        val vm = SwipeViewModel(
            assetRepository, sessionRepository, swipeDecisionRepository, albumRepository,
            sessionManager, applyUseCase, localMediaRepository, otherOwners
        )
        // Sort on the test's dispatcher, so every step runs in order on this thread.
        vm.sortDispatcher = dispatcher
        vm.initAlbum(album, userQuotaBytes = 5_000L)
        vm.await { it.assets.size == expectedAssets && !it.isLoading && !it.isFetchingAssets }
        return vm
    }

    private fun SwipeViewModel.decisions() = uiState.value.decisions

    private fun applyResult(
        toDelete: List<String> = emptyList(),
        toLock: List<String> = emptyList(),
        deletedAssets: List<Asset> = emptyList(),
        failedFavoriteIds: Set<String> = emptySet(),
        failed: Set<ApplySwipeDecisionsUseCase.SyncStep> = emptySet(),
        permissionDenied: Boolean = false
    ) = ApplyResult(
        toDelete = toDelete, toLock = toLock,
        deletedAssets = deletedAssets, failedSteps = failed, failedFavoriteIds = failedFavoriteIds,
        permissionDenied = permissionDenied
    )

    // --- loading ---

    @Test
    fun `opening an album loads its assets from the first one`() {
        val vm = openAlbum()
        val state = vm.uiState.value

        assertEquals(listOf("a1", "a2", "a3", "a4"), state.assets.map { it.id })
        assertEquals(0, state.currentIndex)
        assertEquals("Trip", state.albumName)
        assertEquals("album", state.albumId)
        assertEquals(4, state.remoteTotalCount)
        assertEquals(5_000L, state.userQuotaBytes)
        assertEquals("https://photos.example.com", state.baseUrl)
        assertNull(state.error)
    }

    @Test
    fun `saved decisions are restored and the first undecided asset is current`() {
        storedDecisions.value = listOf(
            entity("a1", "KEEP", synced = true), entity("a2", "DELETE"), entity("gone", "KEEP")
        )
        val vm = openAlbum()
        val state = vm.uiState.value

        assertEquals(2, state.currentIndex)
        // Decisions for assets that are no longer in the album are dropped.
        assertEquals(mapOf("a1" to SwipeDecision.KEEP, "a2" to SwipeDecision.DELETE), state.decisions)
        // Only the decisions not yet applied to the server can be undone.
        assertEquals(listOf("a2"), state.history)
    }

    @Test
    fun `decisions survive a partial batch while the sync is still paging`() {
        val batches = MutableStateFlow(AssetBatch(assets = assets, total = assets.size))
        every { assetRepository.getAssetsByAlbum("album", any(), any(), any(), any()) } returns batches
        val vm = openAlbum()
        vm.onSwipe(SwipeDecision.KEEP)
        vm.onSwipe(SwipeDecision.KEEP)

        batches.value = AssetBatch(assets = listOf(a3, a4), total = 4, isSyncing = true)
        val partial = vm.await { it.assets.map { a -> a.id } == listOf("a3", "a4") }
        assertEquals(mapOf("a1" to SwipeDecision.KEEP, "a2" to SwipeDecision.KEEP), partial.decisions)
        assertEquals(listOf("a1", "a2"), partial.history)

        // A complete batch still drops the decisions of assets that really left the album.
        batches.value = AssetBatch(assets = listOf(a2, a3, a4), total = 3)
        val complete = vm.await { !it.isFetchingAssets && it.assets.size == 3 }
        assertEquals(mapOf("a2" to SwipeDecision.KEEP), complete.decisions)
    }

    @Test
    fun `an unknown saved decision counts as keep`() {
        storedDecisions.value = listOf(entity("a1", "SOMETHING_NEW"))
        assertEquals(SwipeDecision.KEEP, openAlbum().decisions()["a1"])
    }

    @Test
    fun `opening the same album again does not reload it`() {
        val vm = openAlbum()
        vm.initAlbum(album)

        verify(exactly = 1) { swipeDecisionRepository.getDecisionsForAlbum("album", "u1") }
    }

    @Test
    fun `the include archived setting is passed to the asset fetch and reloads it when changed`() {
        val vm = openAlbum()
        verify { assetRepository.getAssetsByAlbum("album", false, "u1", any(), any()) }
        assertFalse(vm.uiState.value.includeArchived)

        includeArchived.value = true
        vm.await { it.includeArchived && !it.isFetchingAssets }
        verify { assetRepository.getAssetsByAlbum("album", true, "u1", any(), any()) }
    }

    @Test
    fun `settings are applied to the state`() {
        val vm = openAlbum()
        swipeSettings.value = settings(autoNextOnFavorite = true, syncLocalDeletion = true, order = SortOrder.SIZE_ASC)

        val state = vm.uiState.value
        assertTrue(state.autoNextOnFav)
        assertTrue(state.syncLocalDeletion)
        assertEquals(SortOrder.SIZE_ASC, state.sortOrder)
        assertEquals(SortCategory.SIZE, state.sortCategory)
        assertEquals(IconPosition.TOP_RIGHT, state.fullscreenButtonPosition)
    }

    @Test
    fun `the sort order decides the sort category`() {
        val vm = openAlbum()
        val expected = mapOf(
            SortOrder.CHRONOLOGICAL_ASC to SortCategory.TIME,
            SortOrder.SHUFFLED to SortCategory.TIME,
            SortOrder.SIZE_DESC to SortCategory.SIZE,
            SortOrder.TYPE_VIDEO_FIRST to SortCategory.TYPE,
            SortOrder.TYPE_PHOTO_FIRST_SHUFFLED to SortCategory.TYPE
        )
        expected.forEach { (order, category) ->
            swipeSettings.value = settings(order = order)
            assertEquals(order.name, category, vm.uiState.value.sortCategory)
        }
    }

    // --- swiping ---

    @Test
    fun `swiping records the decision, moves on and saves it`() {
        val vm = openAlbum()
        vm.onSwipe(SwipeDecision.DELETE)

        assertEquals(SwipeDecision.DELETE, vm.decisions()["a1"])
        assertEquals(1, vm.uiState.value.currentIndex)
        assertEquals(listOf("a1"), vm.uiState.value.history)
        coVerify { swipeDecisionRepository.saveDecision("a1", "album", "u1", "DELETE", 100L) }
    }

    @Test
    fun `full resolution lasts for one photo unless it is locked`() {
        val vm = openAlbum()
        vm.toggleFullResolution()
        assertTrue(vm.uiState.value.isFullResolution)
        assertFalse(vm.uiState.value.staysFullResolution)
        vm.onSwipe(SwipeDecision.KEEP)
        assertFalse(vm.uiState.value.isFullResolution)

        vm.toggleFullResolutionLock()
        vm.onSwipe(SwipeDecision.KEEP)
        vm.undo()
        assertTrue(vm.uiState.value.isFullResolution)
        assertTrue(vm.uiState.value.staysFullResolution)

        // A tap takes the lock off again.
        vm.toggleFullResolution()
        assertFalse(vm.uiState.value.isFullResolution)
        assertFalse(vm.uiState.value.staysFullResolution)
    }

    @Test
    fun `full resolution also ends with a jump or a bulk action`() {
        val vm = openAlbum()
        vm.toggleFullResolution()
        vm.onMoveToAsset(0)
        assertTrue(vm.uiState.value.isFullResolution)
        vm.onMoveToAsset(1)
        assertFalse(vm.uiState.value.isFullResolution)

        vm.toggleFullResolution()
        vm.enterBulkMode(isDelete = false)
        vm.setBulkSelection(setOf("a2"), last = 1)
        vm.executeBulkAction()
        assertFalse(vm.uiState.value.isFullResolution)
    }

    @Test
    fun `a photo whose original fails to load does not take the lock off`() {
        val vm = openAlbum()
        vm.toggleFullResolutionLock()
        vm.onFullResolutionFailed()
        assertFalse(vm.uiState.value.isFullResolution)
        vm.onSwipe(SwipeDecision.KEEP)
        assertTrue(vm.uiState.value.isFullResolution)
    }

    @Test
    fun `swiping skips assets that already have a decision`() {
        storedDecisions.value = listOf(entity("a2", "KEEP"))
        val vm = openAlbum()
        assertEquals(0, vm.uiState.value.currentIndex)

        vm.onSwipe(SwipeDecision.KEEP)

        assertEquals(2, vm.uiState.value.currentIndex)
    }

    @Test
    fun `swiping the last asset moves past the end`() {
        val vm = openAlbum()
        repeat(4) { vm.onSwipe(SwipeDecision.KEEP) }

        assertEquals(4, vm.uiState.value.currentIndex)
        assertNull(vm.uiState.value.currentAsset)

        vm.onSwipe(SwipeDecision.KEEP)
        coVerify(exactly = 4) { swipeDecisionRepository.saveDecision(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `only the swipe that sorts the last photo marks the album as just finished`() {
        val vm = openAlbum()
        repeat(3) { vm.onSwipe(SwipeDecision.KEEP) }
        assertFalse(vm.uiState.value.hasJustFinishedAlbum)

        vm.onSwipe(SwipeDecision.DELETE)
        assertTrue(vm.uiState.value.hasJustFinishedAlbum)

        vm.onFinishedAlbumShown()
        assertFalse(vm.uiState.value.hasJustFinishedAlbum)

        // Going back to a sorted photo and swiping it again finishes nothing new.
        vm.onMoveToAsset(3)
        vm.onSwipe(SwipeDecision.KEEP)
        assertEquals(4, vm.uiState.value.currentIndex)
        assertFalse(vm.uiState.value.hasJustFinishedAlbum)
    }

    @Test
    fun `reaching the end with a skipped photo left does not finish the album`() {
        val vm = openAlbum()
        vm.onMoveToAsset(3)
        vm.onSwipe(SwipeDecision.KEEP)

        assertFalse(vm.uiState.value.hasJustFinishedAlbum)
    }

    @Test
    fun `undoing the last swipe takes the finished mark back`() {
        val vm = openAlbum()
        repeat(4) { vm.onSwipe(SwipeDecision.KEEP) }
        vm.undo()

        assertFalse(vm.uiState.value.hasJustFinishedAlbum)
    }

    @Test
    fun `opening a sorted album does not mark it as just finished`() {
        storedDecisions.value = assets.map { entity(it.id, "KEEP") }
        val vm = openAlbum()

        assertEquals(4, vm.uiState.value.currentIndex)
        assertFalse(vm.uiState.value.hasJustFinishedAlbum)
    }

    @Test
    fun `a bulk action on the last photos finishes the album`() {
        val vm = openAlbum()
        vm.enterBulkMode(isDelete = true)
        vm.setBulkSelection(setOf("a1", "a2", "a3", "a4"), last = 3)
        vm.executeBulkAction()

        assertTrue(vm.uiState.value.hasJustFinishedAlbum)
    }

    @Test
    fun `swiping does not save anything without a session`() {
        val vm = openAlbum()
        sessionConfig.value = null
        vm.onSwipe(SwipeDecision.KEEP)

        assertEquals(SwipeDecision.KEEP, vm.decisions()["a1"])
        coVerify(exactly = 0) { swipeDecisionRepository.saveDecision(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `archive and lock are swipes too`() {
        val vm = openAlbum()
        vm.toggleArchive()
        vm.toggleLock()

        assertEquals(SwipeDecision.ARCHIVE, vm.decisions()["a1"])
        assertEquals(SwipeDecision.LOCK, vm.decisions()["a2"])
    }

    @Test
    fun `undo takes back the last swipe`() {
        val vm = openAlbum()
        vm.onSwipe(SwipeDecision.KEEP)
        vm.onSwipe(SwipeDecision.DELETE)

        vm.undo()

        assertNull(vm.decisions()["a2"])
        assertEquals(SwipeDecision.KEEP, vm.decisions()["a1"])
        assertEquals(1, vm.uiState.value.currentIndex)
        assertEquals(listOf("a1"), vm.uiState.value.history)
        coVerify { swipeDecisionRepository.removeDecision("a2", "u1") }
    }

    @Test
    fun `undo with nothing to undo does nothing`() {
        val vm = openAlbum()
        vm.undo()

        coVerify(exactly = 0) { swipeDecisionRepository.removeDecision(any(), any()) }
    }

    @Test
    fun `a specific decision can be undone out of order`() {
        val vm = openAlbum()
        vm.onSwipe(SwipeDecision.KEEP)
        vm.onSwipe(SwipeDecision.DELETE)

        vm.undoSpecificDecision("a1")

        assertEquals(mapOf("a2" to SwipeDecision.DELETE), vm.decisions())
        assertEquals(listOf("a2"), vm.uiState.value.history)
        coVerify { swipeDecisionRepository.removeDecision("a1", "u1") }
    }

    @Test
    fun `a swipe doesn't sort the whole album again`() {
        var sorts = 0
        every { assetRepository.applySort(any(), any(), any()) } answers { sorts++; firstArg() }
        val vm = openAlbum()
        val sortsAfterOpening = sorts
        assertTrue(sortsAfterOpening > 0)

        vm.onSwipe(SwipeDecision.KEEP)
        storedDecisions.value = listOf(entity("a1", "KEEP"))
        storedDecisions.value = listOf(entity("a1", "KEEP"), entity("a2", "DELETE"))

        assertEquals(sortsAfterOpening, sorts)
        assertEquals(listOf("a1", "a2", "a3", "a4"), vm.uiState.value.assets.map { it.id })
    }

    @Test
    fun `changing the sort order sorts again`() {
        var sorts = 0
        every { assetRepository.applySort(any(), any(), any()) } answers { sorts++; firstArg() }
        val vm = openAlbum()
        val sortsAfterOpening = sorts

        vm.setSortOrder(SortOrder.SIZE_DESC)
        // Any later refresh now sorts for the new order.
        storedDecisions.value = listOf(entity("a1", "KEEP"))
        vm.await { it.sortOrder == SortOrder.SIZE_DESC && !it.isLoading }

        assertTrue(sorts > sortsAfterOpening)
    }

    @Test
    fun `a quick undo is written after the swipe it takes back`() {
        val gate = CompletableDeferred<Unit>()
        coEvery { swipeDecisionRepository.saveDecision(any(), any(), any(), any(), any(), any()) } coAnswers { gate.await() }
        val vm = openAlbum()

        vm.onSwipe(SwipeDecision.DELETE)
        vm.undo()
        dispatcher.scheduler.advanceUntilIdle()
        // The save is still running, so the removal waits behind it instead of overtaking it.
        coVerify(exactly = 0) { swipeDecisionRepository.removeDecision(any(), any()) }

        gate.complete(Unit)
        dispatcher.scheduler.advanceUntilIdle()

        coVerifyOrder {
            swipeDecisionRepository.saveDecision("a1", "album", "u1", "DELETE", 100L)
            swipeDecisionRepository.removeDecision("a1", "u1")
        }
    }

    @Test
    fun `a queued write keeps the account of the swipe`() {
        val gate = CompletableDeferred<Unit>()
        coEvery { swipeDecisionRepository.saveDecision(any(), any(), any(), any(), any(), any()) } coAnswers { gate.await() }
        val vm = openAlbum()

        vm.onSwipe(SwipeDecision.KEEP)
        vm.onSwipe(SwipeDecision.DELETE)
        sessionConfig.value = SessionConfig("https://other.example.com", "key2", "u2")
        gate.complete(Unit)
        dispatcher.scheduler.advanceUntilIdle()

        coVerify { swipeDecisionRepository.saveDecision("a2", "album", "u1", "DELETE", 200L) }
        coVerify(exactly = 0) { swipeDecisionRepository.saveDecision(any(), any(), "u2", any(), any(), any()) }
    }

    @Test
    fun `a failing write doesn't stop the ones after it`() {
        coEvery { swipeDecisionRepository.saveDecision("a1", any(), any(), any(), any(), any()) } throws java.io.IOException("disk")
        val vm = openAlbum()

        vm.onSwipe(SwipeDecision.KEEP)
        vm.onSwipe(SwipeDecision.DELETE)
        dispatcher.scheduler.advanceUntilIdle()

        coVerify { swipeDecisionRepository.saveDecision("a2", "album", "u1", "DELETE", 200L) }
    }

    // --- favourites, rotation, navigation ---

    @Test
    fun `favouriting flips the local flag`() {
        val vm = openAlbum()
        vm.toggleFavorite()
        assertTrue(vm.uiState.value.isFavorite("a1"))

        vm.toggleFavoriteFor("a1")
        assertFalse(vm.uiState.value.isFavorite("a1"))
        assertEquals(0, vm.uiState.value.currentIndex)
    }

    @Test
    fun `favouriting the current asset also keeps it when auto next is on`() {
        val vm = openAlbum()
        swipeSettings.value = settings(autoNextOnFavorite = true)

        vm.toggleFavorite()

        assertEquals(SwipeDecision.KEEP, vm.decisions()["a1"])
        assertEquals(1, vm.uiState.value.currentIndex)
    }

    @Test
    fun `favouriting another asset never swipes with auto next on`() {
        val vm = openAlbum()
        swipeSettings.value = settings(autoNextOnFavorite = true)

        vm.toggleFavoriteFor("a3")

        assertTrue(vm.decisions().isEmpty())
    }

    @Test
    fun `a swipe action records the decision it stands for`() {
        val vm = openAlbum()
        vm.performSwipeAction(SwipeAction.KEEP)
        vm.performSwipeAction(SwipeAction.DELETE)
        vm.performSwipeAction(SwipeAction.ARCHIVE)
        vm.performSwipeAction(SwipeAction.LOCK)

        assertEquals(
            mapOf(
                "a1" to SwipeDecision.KEEP, "a2" to SwipeDecision.DELETE,
                "a3" to SwipeDecision.ARCHIVE, "a4" to SwipeDecision.LOCK
            ),
            vm.decisions()
        )
    }

    @Test
    fun `a swipe that ends after an undo does not land on the restored photo`() {
        val vm = openAlbum()
        vm.performSwipeAction(SwipeAction.KEEP, "a1")

        // The card of a2 is still flying off when a1 comes back.
        vm.undo()
        vm.performSwipeAction(SwipeAction.DELETE, "a2")

        assertTrue(vm.decisions().isEmpty())
        assertEquals("a1", vm.uiState.value.currentAsset?.id)
    }

    @Test
    fun `the undo swipe action takes back the last decision`() {
        val vm = openAlbum()
        vm.performSwipeAction(SwipeAction.KEEP)

        vm.performSwipeAction(SwipeAction.UNDO)

        assertTrue(vm.decisions().isEmpty())
        assertEquals(0, vm.uiState.value.currentIndex)
    }

    @Test
    fun `the details swipe action leaves the deck alone`() {
        val vm = openAlbum()

        vm.performSwipeAction(SwipeAction.DETAILS)

        assertTrue(vm.decisions().isEmpty())
        assertEquals(0, vm.uiState.value.currentIndex)
    }

    @Test
    fun `the album swipe action opens the album picker and leaves the deck alone`() {
        val vm = openAlbum()

        vm.performSwipeAction(SwipeAction.ALBUM)

        assertTrue(vm.uiState.value.showAddToAlbumDialog)
        assertTrue(vm.decisions().isEmpty())
        assertEquals(0, vm.uiState.value.currentIndex)
    }

    @Test
    fun `the rating swipe action opens the rating dialog and leaves the deck alone`() {
        val vm = openAlbum()

        vm.performSwipeAction(SwipeAction.RATING)

        assertTrue(vm.uiState.value.showRatingDialog)
        assertTrue(vm.decisions().isEmpty())
        assertEquals(0, vm.uiState.value.currentIndex)

        vm.dismissRatingDialog()

        assertFalse(vm.uiState.value.showRatingDialog)
    }

    @Test
    fun `rating the current asset sends the stars to the server`() {
        val vm = openAlbum()
        var result: Pair<Boolean, Int>? = null

        vm.rateCurrentAsset(4) { ok, stars, _ -> result = ok to stars }

        assertEquals(true to 4, result)
        coVerify { assetRepository.updateAssets(listOf("a1"), null, null, 4) }
    }

    @Test
    fun `a rating shows up on the asset once it is saved`() {
        val vm = openAlbum()

        vm.rateCurrentAsset(5) { _, _, _ -> }

        assertEquals(5, vm.uiState.value.assets.first { it.id == "a1" }.exifInfo?.rating)
    }

    @Test
    fun `a rejected rating leaves the asset as it was`() {
        coEvery { assetRepository.updateAssets(any(), any(), any(), any()) } throws IOException("offline")
        val vm = openAlbum()

        vm.rateCurrentAsset(5) { _, _, _ -> }

        assertEquals(null, vm.uiState.value.assets.first { it.id == "a1" }.exifInfo?.rating)
    }

    @Test
    fun `a rejected rating reports failure`() {
        coEvery { assetRepository.updateAssets(any(), any(), any(), any()) } throws IOException("offline")
        val vm = openAlbum()
        var result: Pair<Boolean, Int>? = null

        vm.rateCurrentAsset(2) { ok, stars, _ -> result = ok to stars }

        assertEquals(false to 2, result)
    }

    /** Favorites saved in a pretend database, as the real one would keep them. */
    private fun storeFavorites(saved: Map<String, Boolean> = emptyMap()) = MutableStateFlow(saved).also { store ->
        every { swipeDecisionRepository.getPendingFavorites("u1") } returns store
        coEvery { swipeDecisionRepository.savePendingFavorite(any(), "u1", any()) } answers {
            store.value += firstArg<String>() to thirdArg<Boolean>()
        }
        coEvery { swipeDecisionRepository.removePendingFavorites(any(), "u1") } answers {
            store.value -= firstArg<Collection<String>>().toSet()
        }
    }

    @Test
    fun `favorites are saved, and taken back when they are undone`() {
        val store = storeFavorites()
        val vm = openAlbum()

        vm.toggleFavoriteFor("a3")
        vm.performSwipeAction(SwipeAction.FAVORITE)
        assertEquals(mapOf("a1" to true, "a3" to true), store.value)

        vm.undo()
        assertEquals(mapOf("a3" to true), store.value)
    }

    @Test
    fun `switching a favorite on and off again leaves nothing to send`() {
        val store = storeFavorites()
        val vm = openAlbum()

        vm.toggleFavorite()
        vm.toggleFavorite()

        assertTrue(store.value.isEmpty())
        assertTrue(vm.uiState.value.localFavorites.isEmpty())
    }

    @Test
    fun `favorites that were not sent are back after a restart, only in their own album`() {
        storeFavorites(mapOf("a1" to true, "elsewhere" to true))

        val vm = openAlbum()

        assertEquals(mapOf("a1" to true), vm.uiState.value.localFavorites)
        assertTrue(vm.uiState.value.isFavorite("a1"))
    }

    @Test
    fun `a favorite sent from the home screen is no longer pending and stays a favorite`() {
        val store = storeFavorites()
        val vm = openAlbum()
        vm.toggleFavorite()

        assets = listOf(a1.copy(isFavorite = true), a2, a3, a4)
        store.value = emptyMap()

        assertTrue(vm.uiState.value.localFavorites.isEmpty())
        assertTrue(vm.uiState.value.isFavorite("a1"))
    }

    @Test
    fun `a favorite switched off while a sync sends it is still sent afterwards`() {
        val store = storeFavorites()
        val vm = openAlbum()
        vm.toggleFavorite()
        val sync = CompletableDeferred<ApplyResult>()
        coEvery { applyUseCase(any(), any(), any(), any(), any(), any(), any(), any()) } coAnswers { sync.await() }
        vm.applyChanges()

        vm.toggleFavorite()
        sync.complete(applyResult())
        vm.await { !it.isSyncing }

        assertEquals(mapOf("a1" to false), store.value)
        assertEquals(mapOf("a1" to false), vm.uiState.value.localFavorites)
    }

    @Test
    fun `the favorite swipe action favorites the current asset and keeps it`() {
        val vm = openAlbum()

        vm.performSwipeAction(SwipeAction.FAVORITE)

        assertTrue(vm.uiState.value.isFavorite("a1"))
        assertEquals(SwipeDecision.KEEP, vm.decisions()["a1"])
        assertEquals(1, vm.uiState.value.currentIndex)
    }

    @Test
    fun `the favorite swipe action does not un-favorite an asset that already is one`() {
        assets = listOf(a1.copy(isFavorite = true), a2, a3, a4)
        val vm = openAlbum()

        vm.performSwipeAction(SwipeAction.FAVORITE)

        assertTrue(vm.uiState.value.isFavorite("a1"))
        assertTrue(vm.uiState.value.localFavorites.isEmpty())
        assertEquals(SwipeDecision.KEEP, vm.decisions()["a1"])
    }

    @Test
    fun `undoing a favorite swipe takes the favorite back`() {
        val vm = openAlbum()
        vm.performSwipeAction(SwipeAction.FAVORITE)

        vm.undo()

        assertFalse(vm.uiState.value.isFavorite("a1"))
        assertTrue(vm.uiState.value.localFavorites.isEmpty())
        assertTrue(vm.decisions().isEmpty())
        assertEquals(0, vm.uiState.value.currentIndex)
    }

    @Test
    fun `undoing a favorite swipe restores a favorite that had been switched off`() {
        assets = listOf(a1.copy(isFavorite = true), a2, a3, a4)
        val vm = openAlbum()
        vm.toggleFavorite()
        vm.performSwipeAction(SwipeAction.FAVORITE)
        assertTrue(vm.uiState.value.isFavorite("a1"))

        vm.undo()

        assertFalse(vm.uiState.value.isFavorite("a1"))
        assertEquals(mapOf("a1" to false), vm.uiState.value.localFavorites)
    }

    @Test
    fun `undoing a favorite swipe leaves an asset that already was a favorite alone`() {
        assets = listOf(a1.copy(isFavorite = true), a2, a3, a4)
        val vm = openAlbum()
        vm.performSwipeAction(SwipeAction.FAVORITE)

        vm.undo()

        assertTrue(vm.uiState.value.isFavorite("a1"))
        assertTrue(vm.uiState.value.localFavorites.isEmpty())
    }

    @Test
    fun `undoing a later swipe keeps an earlier swipe's favorite`() {
        val vm = openAlbum()
        vm.performSwipeAction(SwipeAction.FAVORITE)
        vm.performSwipeAction(SwipeAction.KEEP)

        vm.undo()

        assertTrue(vm.uiState.value.isFavorite("a1"))
        assertEquals(mapOf("a1" to SwipeDecision.KEEP), vm.decisions())
    }

    @Test
    fun `undoing a favorite swipe from the summary takes the favorite back too`() {
        val vm = openAlbum()
        vm.performSwipeAction(SwipeAction.FAVORITE)
        vm.performSwipeAction(SwipeAction.KEEP)

        vm.undoSpecificDecision("a1")

        assertFalse(vm.uiState.value.isFavorite("a1"))
        assertEquals(mapOf("a2" to SwipeDecision.KEEP), vm.decisions())
    }

    @Test
    fun `rotating turns a quarter each time, wraps around and is saved`() {
        val vm = openAlbum()

        repeat(4) { vm.rotateCurrentAsset() }

        assertEquals(0, vm.uiState.value.getRotation("a1"))
        coVerify { assetRepository.updateAssetRotation("a1", "u1", 90) }
        coVerify { assetRepository.updateAssetRotation("a1", "u1", 180) }
        coVerify { assetRepository.updateAssetRotation("a1", "u1", 270) }
        coVerify { assetRepository.updateAssetRotation("a1", "u1", 0) }
    }

    @Test
    fun `moving to an asset stays within the list`() {
        val vm = openAlbum()
        vm.onMoveToAsset(2)
        assertEquals(2, vm.uiState.value.currentIndex)

        vm.onMoveToAsset(9)
        vm.onMoveToAsset(-1)
        assertEquals(2, vm.uiState.value.currentIndex)
    }

    @Test
    fun `the next unprocessed index skips decided assets and reports the end`() {
        storedDecisions.value = listOf(entity("a2", "KEEP"))
        val vm = openAlbum()

        assertEquals(2, vm.getNextUnprocessedIndex())

        vm.onMoveToAsset(3)
        assertEquals(-1, vm.getNextUnprocessedIndex())
    }

    @Test
    fun `changing the sort order saves it and shows the loading state`() {
        val vm = openAlbum()
        vm.setSortOrder(SortOrder.SIZE_DESC)

        assertEquals(SortOrder.SIZE_DESC, vm.uiState.value.sortOrder)
        assertTrue(vm.uiState.value.isLoading)
        coVerify { sessionRepository.saveSortOrder(SortOrder.SIZE_DESC) }
    }

    @Test
    fun `choosing the current sort order again does nothing`() {
        val vm = openAlbum()
        vm.setSortOrder(SortOrder.CHRONOLOGICAL_DESC)

        assertFalse(vm.uiState.value.isLoading)
        coVerify(exactly = 0) { sessionRepository.saveSortOrder(any()) }
    }

    // --- bulk mode ---

    @Test
    fun `bulk delete marks the selection, saves it and moves past it`() {
        val vm = openAlbum()
        vm.enterBulkMode(isDelete = true)
        assertTrue(vm.uiState.value.isBulkDeleteMode)

        vm.setBulkSelection(setOf("a1", "a2"), last = 1)
        vm.executeBulkAction()

        val state = vm.uiState.value
        assertEquals(mapOf("a1" to SwipeDecision.DELETE, "a2" to SwipeDecision.DELETE), state.decisions)
        assertEquals(2, state.currentIndex)
        assertFalse(state.isBulkDeleteMode)
        assertTrue(state.bulkSelection.isEmpty())
        assertNull(state.bulkLastIndex)
        coVerify { swipeDecisionRepository.saveDecision("a1", "album", "u1", "DELETE", 100L) }
        coVerify { swipeDecisionRepository.saveDecision("a2", "album", "u1", "DELETE", 200L) }
    }

    @Test
    fun `bulk keep marks the selection as keep`() {
        val vm = openAlbum()
        vm.enterBulkMode(isDelete = false)
        vm.setBulkSelection(setOf("a3"), last = 2)
        vm.executeBulkAction()

        assertEquals(mapOf("a3" to SwipeDecision.KEEP), vm.decisions())
        assertEquals(3, vm.uiState.value.currentIndex)
    }

    @Test
    fun `an empty bulk selection just leaves bulk mode`() {
        val vm = openAlbum()
        vm.enterBulkMode(isDelete = true)
        vm.executeBulkAction()

        assertFalse(vm.uiState.value.isBulkDeleteMode)
        assertTrue(vm.decisions().isEmpty())
        coVerify(exactly = 0) { swipeDecisionRepository.saveDecision(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `leaving bulk mode drops the selection`() {
        val vm = openAlbum()
        vm.enterBulkMode(isDelete = false)
        vm.setBulkSelection(setOf("a1"))
        vm.exitBulkMode()

        assertFalse(vm.uiState.value.isBulkKeepMode)
        assertTrue(vm.uiState.value.bulkSelection.isEmpty())
    }

    @Test
    fun `a pending decision on a photo skipped as not owned is dropped`() {
        // x1 has an unsynced decision from before it was skipped; x2 was only ever synced, so it stays.
        every { assetRepository.getAssetsByAlbum(any(), any(), any(), any(), any()) } answers {
            if (firstArg<String>() == "album") {
                flowOf(AssetBatch(assets = assets, total = assets.size, foreignAssetIds = setOf("x1", "x2")))
            } else flowOf(AssetBatch(assets = emptyList(), total = 0))
        }
        coEvery { swipeDecisionRepository.getUnsyncedAssetIds("u1") } returns listOf("x1", "a1")

        openAlbum()

        coVerify { swipeDecisionRepository.removeDecisions(listOf("x1"), "u1") }
    }

    @Test
    fun `an album with only other users' photos is recorded as having nothing to sort`() {
        every { assetRepository.getAssetsByAlbum(any(), any(), any(), any(), any()) } answers {
            if (firstArg<String>() == "album") {
                flowOf(AssetBatch(assets = emptyList(), total = 0, foreignAssetIds = setOf("x1")))
            } else flowOf(AssetBatch(assets = emptyList(), total = 0))
        }

        openAlbum(expectedAssets = 0)

        coVerify { sessionRepository.setNothingToSort("u1", "album", true) }
    }

    @Test
    fun `an album with photos of your own is recorded as having something to sort`() {
        openAlbum()

        coVerify { sessionRepository.setNothingToSort("u1", "album", false) }
    }

    @Test
    fun `a cache batch or a failed fetch leaves the nothing to sort record alone`() {
        // A cache-only batch, then a finished load that returned nothing and skipped nothing (a failed fetch).
        every { assetRepository.getAssetsByAlbum(any(), any(), any(), any(), any()) } answers {
            if (firstArg<String>() == "album") {
                flowOf(AssetBatch(assets = assets, total = assets.size, isLocalCache = true))
            } else flowOf(AssetBatch(assets = emptyList(), total = 0))
        }
        openAlbum()
        every { assetRepository.getAssetsByAlbum(any(), any(), any(), any(), any()) } returns
            flowOf(AssetBatch(assets = emptyList(), total = 0))
        openAlbum(expectedAssets = 0)

        coVerify(exactly = 0) { sessionRepository.setNothingToSort(any(), any(), any()) }
    }

    // --- dialogs and requests ---

    @Test
    fun `the add to album dialog lists real albums only`() {
        val real = Album("r1", "Pets", assetCount = 3, albumThumbnailAssetId = null)
        val virtual = Album(Album.VIRTUAL_ORPHANS_ID, "Orphans", assetCount = 0, albumThumbnailAssetId = null)
        coEvery { albumRepository.getAlbumsRaw() } returns listOf(real, virtual)
        val vm = openAlbum()

        vm.openAddToAlbumDialog()

        assertTrue(vm.uiState.value.showAddToAlbumDialog)
        assertEquals(listOf(real), vm.uiState.value.albumsForAddToAlbum)
        assertFalse(vm.uiState.value.isFetchingAlbumsForDialog)

        vm.dismissAddToAlbumDialog()
        assertFalse(vm.uiState.value.showAddToAlbumDialog)
    }

    @Test
    fun `the add to album dialog hides albums shared with you as a viewer`() {
        val mine = Album("r1", "Pets", assetCount = 3, albumThumbnailAssetId = null, ownerId = "u1", albumUsers = emptyList())
        val editable = Album(
            "r2", "Family", assetCount = 3, albumThumbnailAssetId = null,
            ownerId = "other", albumUsers = listOf(AlbumUser(AlbumMember("u1"), "editor"))
        )
        val viewOnly = Album(
            "r3", "Grandma", assetCount = 3, albumThumbnailAssetId = null,
            ownerId = "other", albumUsers = listOf(AlbumUser(AlbumMember("u1"), "viewer"))
        )
        coEvery { albumRepository.getAlbumsRaw() } returns listOf(mine, editable, viewOnly)
        val vm = openAlbum()

        vm.openAddToAlbumDialog()

        assertEquals(listOf(mine, editable), vm.uiState.value.albumsForAddToAlbum)
    }

    @Test
    fun `the add to album dialog puts recently used albums first`() {
        val pets = Album("r1", "Pets", assetCount = 3, albumThumbnailAssetId = null)
        val food = Album("r2", "Food", assetCount = 3, albumThumbnailAssetId = null)
        val trips = Album("r3", "Trips", assetCount = 3, albumThumbnailAssetId = null)
        val work = Album("r4", "Work", assetCount = 3, albumThumbnailAssetId = null)
        coEvery { albumRepository.getAlbumsRaw() } returns listOf(pets, food, trips, work)
        recentAlbumIds.value = listOf("r3", "deleted", "r1")
        val vm = openAlbum()

        vm.openAddToAlbumDialog()

        assertEquals(listOf(trips, pets, food, work), vm.uiState.value.albumsForAddToAlbum)
    }

    @Test
    fun `the add to album dialog survives a failing album request`() {
        coEvery { albumRepository.getAlbumsRaw() } throws IOException("offline")
        val vm = openAlbum()

        vm.openAddToAlbumDialog()

        assertTrue(vm.uiState.value.showAddToAlbumDialog)
        assertFalse(vm.uiState.value.isFetchingAlbumsForDialog)
    }

    @Test
    fun `adding the current asset to an album reports success`() {
        val target = Album("r1", "Pets", assetCount = 3, albumThumbnailAssetId = null)
        coEvery { albumRepository.addAssetToAlbum("r1", "a1") } returns Result.success(Unit)
        val vm = openAlbum()
        var result: Pair<Boolean, String>? = null

        vm.addCurrentAssetToAlbum(target) { ok, name, _ -> result = ok to name }

        assertEquals(true to "Pets", result)
        coVerify { assetRepository.deleteAlbumAssets(Album.VIRTUAL_ORPHANS_ID, "u1", listOf("a1")) }
    }

    @Test
    fun `a rejected album add reports failure and changes nothing`() {
        val target = Album("r1", "Pets", assetCount = 3, albumThumbnailAssetId = null)
        coEvery { albumRepository.addAssetToAlbum(any(), any()) } returns Result.failure(IOException("403"))
        val vm = openAlbum()
        var result: Pair<Boolean, String>? = null

        vm.addCurrentAssetToAlbum(target) { ok, name, _ -> result = ok to name }

        assertEquals(false to "Pets", result)
        coVerify(exactly = 0) { assetRepository.deleteAlbumAssets(any(), any(), any()) }
    }

    @Test
    fun `a crashing album add reports failure`() {
        val target = Album("r1", "Pets", assetCount = 3, albumThumbnailAssetId = null)
        coEvery { albumRepository.addAssetToAlbum(any(), any()) } throws IllegalStateException("boom")
        val vm = openAlbum()
        var result: Pair<Boolean, String>? = null

        vm.addCurrentAssetToAlbum(target) { ok, name, _ -> result = ok to name }

        assertEquals(false to "Pets", result)
    }

    private fun refusedFor(permission: String) = HttpException(
        Response.error<Unit>(403, """{"message":"Missing required permission: $permission"}""".toResponseBody())
    )

    @Test
    fun `an album add refused for a permission names it`() {
        val target = Album("r1", "Pets", assetCount = 3, albumThumbnailAssetId = null)
        coEvery { albumRepository.addAssetToAlbum(any(), any()) } returns Result.failure(refusedFor("albumAsset.create"))
        val vm = openAlbum()
        var outcome: Pair<Boolean, String?>? = null

        vm.addCurrentAssetToAlbum(target) { ok, _, missing -> outcome = ok to missing }

        assertEquals(false to "albumAsset.create", outcome)
    }

    @Test
    fun `a new album refused for a permission names it`() {
        coEvery { albumRepository.createAlbum("Fresh", listOf("a1")) } returns Result.failure(refusedFor("album.create"))
        val vm = openAlbum()
        var outcome: Pair<Boolean, String?>? = null

        vm.createAlbumWithCurrentAsset("Fresh") { ok, _, missing -> outcome = ok to missing }

        assertEquals(false to "album.create", outcome)
    }

    @Test
    fun `an album add that fails for another reason names no permission`() {
        val target = Album("r1", "Pets", assetCount = 3, albumThumbnailAssetId = null)
        coEvery { albumRepository.addAssetToAlbum(any(), any()) } returns Result.failure(IOException("offline"))
        val vm = openAlbum()
        var outcome: Pair<Boolean, String?>? = null

        vm.addCurrentAssetToAlbum(target) { ok, _, missing -> outcome = ok to missing }

        assertEquals(false to null, outcome)
    }

    @Test
    fun `a successful album add is remembered as recently used`() {
        val target = Album("r1", "Pets", assetCount = 3, albumThumbnailAssetId = null)
        coEvery { albumRepository.addAssetToAlbum("r1", "a1") } returns Result.success(Unit)
        val vm = openAlbum()

        vm.addCurrentAssetToAlbum(target) { _, _, _ -> }

        coVerify { sessionRepository.addRecentAlbumId("r1") }
    }

    @Test
    fun `a rejected album add is not remembered as recently used`() {
        val target = Album("r1", "Pets", assetCount = 3, albumThumbnailAssetId = null)
        coEvery { albumRepository.addAssetToAlbum(any(), any()) } returns Result.failure(IOException("403"))
        val vm = openAlbum()

        vm.addCurrentAssetToAlbum(target) { _, _, _ -> }

        coVerify(exactly = 0) { sessionRepository.addRecentAlbumId(any()) }
    }

    @Test
    fun `a newly created album is remembered as recently used`() {
        val created = Album("n1", "Fresh", assetCount = 1, albumThumbnailAssetId = null)
        coEvery { albumRepository.createAlbum("Fresh", listOf("a1")) } returns Result.success(created)
        val vm = openAlbum()
        var result: Pair<Boolean, String>? = null

        vm.createAlbumWithCurrentAsset("Fresh") { ok, name, _ -> result = ok to name }

        assertEquals(true to "Fresh", result)
        coVerify { sessionRepository.addRecentAlbumId("n1") }
    }

    // --- add to album: ticks, removal, multi-select ---

    private val pets = Album("r1", "Pets", assetCount = 3, albumThumbnailAssetId = null)
    private val food = Album("r2", "Food", assetCount = 5, albumThumbnailAssetId = null)

    /** Opens the dialog on the first asset, a1, which the server says is already in [holding]. */
    private fun dialogOpenWith(holding: List<Album>): SwipeViewModel {
        coEvery { albumRepository.getAlbumsRaw() } returns listOf(pets, food)
        coEvery { albumRepository.getAlbumsForAsset("a1") } returns holding
        val vm = openAlbum()
        vm.openAddToAlbumDialog()
        return vm
    }

    @Test
    fun `the add to album dialog ticks the albums that already hold the asset`() {
        val vm = dialogOpenWith(holding = listOf(food))

        assertEquals(setOf("r2"), vm.uiState.value.albumIdsContainingAsset)
        assertFalse(vm.uiState.value.isLoadingAlbumMembership)

        vm.dismissAddToAlbumDialog()
        assertTrue(vm.uiState.value.albumIdsContainingAsset.isEmpty())
    }

    @Test
    fun `virtual collections are never ticked`() {
        val orphans = Album(Album.VIRTUAL_ORPHANS_ID, "Orphans", assetCount = 0, albumThumbnailAssetId = null)
        val vm = dialogOpenWith(holding = listOf(orphans, pets))

        assertEquals(setOf("r1"), vm.uiState.value.albumIdsContainingAsset)
    }

    @Test
    fun `the add to album dialog survives a failing membership request`() {
        coEvery { albumRepository.getAlbumsRaw() } returns listOf(pets, food)
        coEvery { albumRepository.getAlbumsForAsset("a1") } throws IOException("offline")
        val vm = openAlbum()

        vm.openAddToAlbumDialog()

        assertTrue(vm.uiState.value.showAddToAlbumDialog)
        assertTrue(vm.uiState.value.albumIdsContainingAsset.isEmpty())
        assertFalse(vm.uiState.value.isLoadingAlbumMembership)
    }

    @Test
    fun `tapping an album without the asset adds it and keeps the dialog open`() {
        coEvery { albumRepository.addAssetToAlbum("r1", "a1") } returns Result.success(Unit)
        val vm = dialogOpenWith(holding = emptyList())
        var outcome: List<Any?>? = null

        vm.toggleAssetInAlbum(pets) { ok, name, removed, missing -> outcome = listOf(ok, name, removed, missing) }

        assertEquals(listOf(true, "Pets", false, null), outcome)
        assertEquals(setOf("r1"), vm.uiState.value.albumIdsContainingAsset)
        assertEquals(4, vm.uiState.value.albumsForAddToAlbum.first { it.id == "r1" }.assetCount)
        assertTrue(vm.uiState.value.albumIdsInFlight.isEmpty())
        assertTrue(vm.uiState.value.showAddToAlbumDialog)
        coVerify { sessionRepository.addRecentAlbumId("r1") }
    }

    @Test
    fun `tapping an album that holds the asset removes it and keeps the dialog open`() {
        coEvery { albumRepository.removeAssetsFromAlbum("r1", listOf("a1")) } returns Result.success(Unit)
        val vm = dialogOpenWith(holding = listOf(pets))
        var outcome: List<Any?>? = null

        vm.toggleAssetInAlbum(pets) { ok, name, removed, missing -> outcome = listOf(ok, name, removed, missing) }

        assertEquals(listOf(true, "Pets", true, null), outcome)
        assertTrue(vm.uiState.value.albumIdsContainingAsset.isEmpty())
        assertEquals(2, vm.uiState.value.albumsForAddToAlbum.first { it.id == "r1" }.assetCount)
        assertTrue(vm.uiState.value.showAddToAlbumDialog)
        coVerify(exactly = 0) { albumRepository.addAssetToAlbum(any(), any()) }
        coVerify { assetRepository.deleteAlbumAssets("r1", "u1", listOf("a1")) }
        coVerify(exactly = 0) { sessionRepository.addRecentAlbumId(any()) }
    }

    @Test
    fun `several albums can be changed in a row`() {
        coEvery { albumRepository.addAssetToAlbum("r1", "a1") } returns Result.success(Unit)
        coEvery { albumRepository.removeAssetsFromAlbum("r2", listOf("a1")) } returns Result.success(Unit)
        val vm = dialogOpenWith(holding = listOf(food))

        vm.toggleAssetInAlbum(pets) { _, _, _, _ -> }
        vm.toggleAssetInAlbum(food) { _, _, _, _ -> }

        assertEquals(setOf("r1"), vm.uiState.value.albumIdsContainingAsset)
        assertTrue(vm.uiState.value.showAddToAlbumDialog)
    }

    @Test
    fun `a failed removal keeps the tick and names the missing permission`() {
        coEvery { albumRepository.removeAssetsFromAlbum("r1", listOf("a1")) } returns
            Result.failure(refusedFor("albumAsset.delete"))
        val vm = dialogOpenWith(holding = listOf(pets))
        var outcome: List<Any?>? = null

        vm.toggleAssetInAlbum(pets) { ok, _, removed, missing -> outcome = listOf(ok, removed, missing) }

        assertEquals(listOf(false, true, "albumAsset.delete"), outcome)
        assertEquals(setOf("r1"), vm.uiState.value.albumIdsContainingAsset)
        assertEquals(3, vm.uiState.value.albumsForAddToAlbum.first { it.id == "r1" }.assetCount)
        assertTrue(vm.uiState.value.albumIdsInFlight.isEmpty())
        coVerify(exactly = 0) { assetRepository.deleteAlbumAssets(any(), any(), any()) }
    }

    @Test
    fun `album changes follow the photo the dialog was opened on`() {
        coEvery { albumRepository.addAssetToAlbum("r1", "a1") } returns Result.success(Unit)
        val vm = dialogOpenWith(holding = emptyList())
        // Something behind the dialog moves the deck on to the next photo.
        vm.onSwipe(SwipeDecision.KEEP)
        assertEquals("a2", vm.uiState.value.currentAsset?.id)

        vm.toggleAssetInAlbum(pets) { _, _, _, _ -> }

        coVerify { albumRepository.addAssetToAlbum("r1", "a1") }
        coVerify(exactly = 0) { albumRepository.addAssetToAlbum(any(), "a2") }
        assertEquals(setOf("r1"), vm.uiState.value.albumIdsContainingAsset)
    }

    @Test
    fun `a removal also follows the photo the dialog was opened on`() {
        coEvery { albumRepository.removeAssetsFromAlbum("r1", listOf("a1")) } returns Result.success(Unit)
        val vm = dialogOpenWith(holding = listOf(pets))
        vm.onSwipe(SwipeDecision.KEEP)

        vm.toggleAssetInAlbum(pets) { _, _, _, _ -> }

        coVerify { albumRepository.removeAssetsFromAlbum("r1", listOf("a1")) }
        coVerify(exactly = 0) { albumRepository.removeAssetsFromAlbum(any(), listOf("a2")) }
        assertTrue(vm.uiState.value.albumIdsContainingAsset.isEmpty())
    }

    @Test
    fun `a settings write that leaves the sort order alone does not reload the photos`() {
        // DataStore emits again after any write, whatever changed, and this stands in for that.
        val sortUpdates = MutableSharedFlow<SortOrder>(replay = 1)
        sortUpdates.tryEmit(SortOrder.CHRONOLOGICAL_DESC)
        every { sessionRepository.sortOrder } returns sortUpdates
        val vm = openAlbum()
        vm.onSwipe(SwipeDecision.KEEP)

        sortUpdates.tryEmit(SortOrder.CHRONOLOGICAL_DESC)

        verify(exactly = 1) { assetRepository.getAssetsByAlbum("album", any(), any(), any(), any()) }
        assertEquals("a2", vm.uiState.value.currentAsset?.id)
    }

    @Test
    fun `a created album joins the open dialog ticked and the dialog stays open`() {
        val created = Album("n1", "Fresh", assetCount = 1, albumThumbnailAssetId = null)
        coEvery { albumRepository.createAlbum("Fresh", listOf("a1")) } returns Result.success(created)
        val vm = dialogOpenWith(holding = listOf(food))
        var result: Pair<Boolean, String>? = null

        vm.createAlbumWithCurrentAsset("Fresh") { ok, name, _ -> result = ok to name }

        val state = vm.uiState.value
        assertEquals(true to "Fresh", result)
        assertTrue(state.showAddToAlbumDialog)
        assertEquals(setOf("r2", "n1"), state.albumIdsContainingAsset)
        assertEquals("n1", state.albumsForAddToAlbum.first().id)
    }

    @Test
    fun `a failed album creation leaves the open dialog as it was`() {
        coEvery { albumRepository.createAlbum("Fresh", listOf("a1")) } returns Result.failure(refusedFor("album.create"))
        val vm = dialogOpenWith(holding = listOf(food))
        val albumsBefore = vm.uiState.value.albumsForAddToAlbum

        vm.createAlbumWithCurrentAsset("Fresh") { _, _, _ -> }

        val state = vm.uiState.value
        assertTrue(state.showAddToAlbumDialog)
        assertEquals(setOf("r2"), state.albumIdsContainingAsset)
        assertEquals(albumsBefore, state.albumsForAddToAlbum)
    }

    @Test
    fun `a failed add leaves the albums as they were`() {
        coEvery { albumRepository.addAssetToAlbum("r1", "a1") } returns Result.failure(IOException("offline"))
        val vm = dialogOpenWith(holding = emptyList())
        var outcome: List<Any?>? = null

        vm.toggleAssetInAlbum(pets) { ok, _, removed, missing -> outcome = listOf(ok, removed, missing) }

        assertEquals(listOf(false, false, null), outcome)
        assertTrue(vm.uiState.value.albumIdsContainingAsset.isEmpty())
        assertTrue(vm.uiState.value.albumIdsInFlight.isEmpty())
    }

    /** Closes the open dialog, moves the deck on to a2, and opens the dialog again there. */
    private fun SwipeViewModel.reopenDialogOnNextPhoto() {
        dismissAddToAlbumDialog()
        onSwipe(SwipeDecision.KEEP)
        openAddToAlbumDialog()
        assertEquals("a2", uiState.value.albumDialogAsset?.id)
    }

    @Test
    fun `an add that finishes after the dialog reopened on another photo does not tick it there`() {
        val reply = CompletableDeferred<Result<Unit>>()
        coEvery { albumRepository.addAssetToAlbum("r1", "a1") } coAnswers { reply.await() }
        coEvery { albumRepository.getAlbumsForAsset("a2") } returns emptyList()
        val vm = dialogOpenWith(holding = emptyList())
        var outcome: Boolean? = null

        vm.toggleAssetInAlbum(pets) { ok, _, _, _ -> outcome = ok }
        vm.reopenDialogOnNextPhoto()
        reply.complete(Result.success(Unit))

        val state = vm.uiState.value
        assertEquals(true, outcome)
        assertTrue(state.showAddToAlbumDialog)
        assertTrue(state.albumIdsContainingAsset.isEmpty())
        assertTrue(state.albumIdsInFlight.isEmpty())
        assertEquals(3, state.albumsForAddToAlbum.first { it.id == "r1" }.assetCount)
        // The change itself still went to a1 and is still recorded.
        coVerify { sessionRepository.addRecentAlbumId("r1") }
    }

    @Test
    fun `a membership reply that arrives after the dialog reopened on another photo is ignored`() {
        val reply = CompletableDeferred<List<Album>>()
        coEvery { albumRepository.getAlbumsRaw() } returns listOf(pets, food)
        coEvery { albumRepository.getAlbumsForAsset("a1") } coAnswers { reply.await() }
        coEvery { albumRepository.getAlbumsForAsset("a2") } returns emptyList()
        val vm = openAlbum()

        vm.openAddToAlbumDialog()
        vm.reopenDialogOnNextPhoto()
        reply.complete(listOf(pets))

        assertTrue(vm.uiState.value.albumIdsContainingAsset.isEmpty())
        assertFalse(vm.uiState.value.isLoadingAlbumMembership)
    }

    @Test
    fun `an album created after the dialog closed is not put into a dialog opened later`() {
        val reply = CompletableDeferred<Result<Album>>()
        val created = Album("n1", "Fresh", assetCount = 1, albumThumbnailAssetId = null)
        coEvery { albumRepository.createAlbum("Fresh", listOf("a1")) } coAnswers { reply.await() }
        coEvery { albumRepository.getAlbumsForAsset("a2") } returns emptyList()
        val vm = dialogOpenWith(holding = emptyList())

        vm.createAlbumWithCurrentAsset("Fresh") { _, _, _ -> }
        vm.reopenDialogOnNextPhoto()
        reply.complete(Result.success(created))

        val state = vm.uiState.value
        assertTrue(state.albumIdsContainingAsset.isEmpty())
        assertTrue(state.albumsForAddToAlbum.none { it.id == "n1" })
    }

    @Test
    fun `a failing local write after a successful add neither crashes nor leaves the album busy`() {
        coEvery { albumRepository.addAssetToAlbum("r1", "a1") } returns Result.success(Unit)
        coEvery { sessionRepository.addRecentAlbumId(any()) } throws IOException("disk full")
        val vm = dialogOpenWith(holding = emptyList())
        var outcome: Boolean? = null

        vm.toggleAssetInAlbum(pets) { ok, _, _, _ -> outcome = ok }

        assertEquals(true, outcome)
        assertEquals(setOf("r1"), vm.uiState.value.albumIdsContainingAsset)
        assertTrue(vm.uiState.value.albumIdsInFlight.isEmpty())
    }

    @Test
    fun `a failing local write after a successful removal neither crashes nor leaves the album busy`() {
        coEvery { albumRepository.removeAssetsFromAlbum("r1", listOf("a1")) } returns Result.success(Unit)
        coEvery { assetRepository.deleteAlbumAssets("r1", any(), any()) } throws IOException("disk full")
        val vm = dialogOpenWith(holding = listOf(pets))
        var outcome: Boolean? = null

        vm.toggleAssetInAlbum(pets) { ok, _, _, _ -> outcome = ok }

        assertEquals(true, outcome)
        assertTrue(vm.uiState.value.albumIdsContainingAsset.isEmpty())
        assertTrue(vm.uiState.value.albumIdsInFlight.isEmpty())
    }

    @Test
    fun `the people dialog opens and closes`() {
        val vm = openAlbum()

        vm.openPeopleDialog()
        assertTrue(vm.uiState.value.showPeopleDialog)

        vm.dismissPeopleDialog()
        assertFalse(vm.uiState.value.showPeopleDialog)
    }

    @Test
    fun `the people button follows the settings`() {
        val vm = openAlbum()
        // Hidden by default, since the face.* / person.* permissions are optional.
        assertFalse(vm.uiState.value.showPeopleButton)
        assertEquals(IconPosition.TOP_LEFT, vm.uiState.value.peopleButtonPosition)

        val base = settings()
        swipeSettings.value = base.copy(
            positions = base.positions.copy(people = IconPosition.BOTTOM_LEFT),
            visibility = base.visibility.copy(people = true)
        )

        assertTrue(vm.uiState.value.showPeopleButton)
        assertEquals(IconPosition.BOTTOM_LEFT, vm.uiState.value.peopleButtonPosition)
    }

    @Test
    fun `download and share requests are delivered to the collector`() = runBlocking {
        val vm = openAlbum()
        vm.downloadAsset(a2)
        vm.shareAsset(a3)

        assertSame(a2, vm.downloadRequestSignal.first())
        assertSame(a3, vm.shareRequestSignal.first())
    }

    @Test
    fun `simple toggles and the tutorial flag`() {
        val vm = openAlbum()
        vm.toggleSummary(true)
        vm.toggleFullscreen(true)
        vm.toggleResetConfirmation(true)
        vm.toggleMute()
        vm.completeSwipeTutorial()

        val state = vm.uiState.value
        assertTrue(state.showSummary && state.isFullscreenMode && state.showResetConfirmation && state.isMuted)
        coVerify { sessionRepository.setHasCompletedSwipeTutorial(true) }

        vm.toggleMute()
        assertFalse(vm.uiState.value.isMuted)
    }

    // --- reset ---

    @Test
    fun `resetting the album removes every decision and starts over`() {
        storedDecisions.value = listOf(entity("a1", "KEEP"), entity("a2", "DELETE"))
        val vm = openAlbum()
        vm.toggleResetConfirmation(true)

        vm.resetAlbumDecisions()

        coVerify { swipeDecisionRepository.deleteDecisionsForAlbum("album", "u1") }
        coVerify { swipeDecisionRepository.removeDecisions(listOf("a1", "a2", "a3", "a4"), "u1") }
        val state = vm.await { it.decisions.isEmpty() && !it.showResetConfirmation }
        assertEquals(0, state.currentIndex)
        assertTrue(state.history.isEmpty())
    }

    // --- applying changes ---

    private fun stubApply(result: ApplyResult) = slot<Map<String, SwipeDecision>>().also { decisions ->
        coEvery {
            applyUseCase(any(), any(), capture(decisions), any(), any(), any(), any(), any())
        } returns result
    }

    @Test
    fun `applying sends the decisions and removes deleted assets from the list`() {
        val vm = openAlbum()
        vm.onSwipe(SwipeDecision.DELETE)
        vm.onSwipe(SwipeDecision.KEEP)
        val sent = stubApply(applyResult(toDelete = listOf("a1"), deletedAssets = listOf(a1)))

        vm.applyChanges()

        assertEquals(mapOf("a1" to SwipeDecision.DELETE, "a2" to SwipeDecision.KEEP), sent.captured)
        val state = vm.await { "a1" !in it.assets.map { a -> a.id } }
        assertEquals(listOf("a2", "a3", "a4"), state.assets.map { it.id })
        assertEquals(mapOf("a2" to SwipeDecision.KEEP), state.decisions)
        assertEquals(3, state.remoteTotalCount)
        assertTrue(state.history.isEmpty())
        assertFalse(state.isSyncing)
        assertFalse(state.showSummary)
    }

    @Test
    fun `what is changed while a sync runs is kept`() {
        val vm = openAlbum()
        vm.onSwipe(SwipeDecision.DELETE)
        vm.onSwipe(SwipeDecision.KEEP)
        val sync = CompletableDeferred<ApplyResult>()
        coEvery { applyUseCase(any(), any(), any(), any(), any(), any(), any(), any()) } coAnswers { sync.await() }
        vm.applyChanges()

        // The summary can be closed during a sync, to go on sorting.
        vm.toggleSummary(false)
        vm.undo()
        vm.onSwipe(SwipeDecision.DELETE)
        vm.onSwipe(SwipeDecision.ARCHIVE)
        vm.toggleFavoriteFor("a4")
        sync.complete(applyResult(toDelete = listOf("a1"), deletedAssets = listOf(a1)))

        val state = vm.await { !it.isSyncing }
        assertEquals(mapOf("a2" to SwipeDecision.DELETE, "a3" to SwipeDecision.ARCHIVE), state.decisions)
        assertEquals("they can still be undone", listOf("a2", "a3"), state.history)
        assertEquals(mapOf("a4" to true), state.localFavorites)
    }

    @Test
    fun `a sync waits for the swipes that are still being saved`() {
        val vm = openAlbum()
        val saved = CompletableDeferred<Unit>()
        coEvery { swipeDecisionRepository.saveDecision(any(), any(), any(), any(), any()) } coAnswers { saved.await() }
        vm.onSwipe(SwipeDecision.ARCHIVE)
        stubApply(applyResult())

        vm.applyChanges()
        coVerify(exactly = 0) { applyUseCase(any(), any(), any(), any(), any(), any(), any(), any()) }

        saved.complete(Unit)
        coVerify(exactly = 1) { applyUseCase(any(), any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a second sync doesn't start while one is running`() {
        val vm = openAlbum()
        vm.onSwipe(SwipeDecision.DELETE)
        val sync = CompletableDeferred<ApplyResult>()
        coEvery { applyUseCase(any(), any(), any(), any(), any(), any(), any(), any()) } coAnswers { sync.await() }

        vm.applyChanges()
        vm.applyChanges()

        coVerify(exactly = 1) { applyUseCase(any(), any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `swipes and undos during a sort of the album are kept`() {
        val batches = MutableStateFlow(AssetBatch(assets = assets, total = assets.size))
        every { assetRepository.getAssetsByAlbum("album", any(), any(), any(), any()) } returns batches
        val vm = openAlbum()
        vm.onSwipe(SwipeDecision.DELETE)
        vm.sortDispatcher = StandardTestDispatcher(dispatcher.scheduler)
        batches.value = AssetBatch(assets = assets + asset("a5"), total = 5)

        vm.undo()
        vm.moveTo("a2")
        vm.onSwipe(SwipeDecision.KEEP)
        dispatcher.scheduler.runCurrent()

        val state = vm.await { it.assets.size == 5 }
        assertEquals(mapOf("a2" to SwipeDecision.KEEP), state.decisions)
        assertEquals(listOf("a2"), state.history)
    }

    private fun SwipeViewModel.moveTo(id: String) = onMoveToAsset(uiState.value.assets.indexOfFirst { it.id == id })

    @Test
    fun `a clean apply shows the success animation for two seconds`() {
        val vm = openAlbum()
        vm.onSwipe(SwipeDecision.KEEP)
        stubApply(applyResult())

        vm.applyChanges()
        assertTrue(vm.uiState.value.showSuccessAnimation)

        dispatcher.scheduler.advanceTimeBy(2_001)
        assertFalse(vm.uiState.value.showSuccessAnimation)
    }

    @Test
    fun `a synced rotation is no longer added on top of the server image`() {
        val vm = openAlbum()
        val rotated = vm.uiState.value.currentAsset!!.id
        vm.rotateCurrentAsset()
        assertEquals(90, vm.uiState.value.getRotation(rotated))
        stubApply(applyResult().copy(syncedRotationIds = setOf(rotated)))

        vm.applyChanges()

        assertEquals(0, vm.uiState.value.getRotation(rotated))
        // The screen is told to drop the old cached images (the signal is buffered).
        val changed = runBlocking { withTimeout(1_000) { vm.imagesChangedSignal.first() } }
        assertEquals(setOf(rotated), changed)
    }

    @Test
    fun `an apply during an album sync stays in the syncing state until the sync settles`() {
        val batches = MutableStateFlow(AssetBatch(assets = assets, total = assets.size))
        every { assetRepository.getAssetsByAlbum("album", any(), any(), any(), any()) } returns batches
        val vm = openAlbum()
        vm.onSwipe(SwipeDecision.KEEP)
        batches.value = AssetBatch(assets = assets, total = assets.size, isSyncing = true)
        vm.await { it.isFetchingAssets }
        vm.toggleSummary(true)
        stubApply(applyResult())

        vm.applyChanges()

        val waiting = vm.uiState.value
        assertTrue(waiting.isSyncing && waiting.showSummary)
        assertFalse(waiting.showSuccessAnimation)

        batches.value = AssetBatch(assets = assets, total = assets.size, isSyncing = false)
        val done = vm.await { !it.isSyncing }
        assertFalse(done.showSummary)
        assertTrue(done.showSuccessAnimation)
    }

    @Test
    fun `an apply with failed steps raises the sync issue signal and no animation`() {
        val vm = openAlbum()
        vm.onSwipe(SwipeDecision.ARCHIVE)
        stubApply(applyResult(failed = setOf(ApplySwipeDecisionsUseCase.SyncStep.entries.first())))

        vm.applyChanges()

        assertFalse(vm.uiState.value.showSuccessAnimation)
        assertEquals(SyncIssue.FAILED, runBlocking { withTimeout(5_000.milliseconds) { vm.syncIssueSignal.first() } })
    }

    @Test
    fun `the summary stays open only when the photos could not be deleted`() {
        fun summaryAfterFailureOf(step: ApplySwipeDecisionsUseCase.SyncStep): Boolean {
            val vm = openAlbum()
            vm.onSwipe(SwipeDecision.DELETE)
            vm.toggleSummary(true)
            stubApply(applyResult(failed = setOf(step)))
            vm.applyChanges()
            // A failed delete doesn't wait for the animation: the photos turn around.
            if (step != ApplySwipeDecisionsUseCase.SyncStep.DELETE) vm.onSummaryAnimationFinished()
            assertFalse(vm.uiState.value.isSyncing)
            return vm.uiState.value.showSummary
        }

        assertTrue(summaryAfterFailureOf(ApplySwipeDecisionsUseCase.SyncStep.DELETE))
        assertFalse(summaryAfterFailureOf(ApplySwipeDecisionsUseCase.SyncStep.FAVORITES))
    }

    @Test
    fun `a quick sync leaves the summary open until its animation is done`() {
        val vm = openAlbum()
        vm.onSwipe(SwipeDecision.DELETE)
        vm.toggleSummary(true)
        stubApply(applyResult(toDelete = listOf("a1"), deletedAssets = listOf(a1)))

        vm.applyChanges()
        val waiting = vm.uiState.value
        assertTrue(waiting.isSyncing && waiting.showSummary)
        assertFalse(waiting.showSuccessAnimation)

        vm.onSummaryAnimationFinished()
        val done = vm.uiState.value
        assertFalse(done.isSyncing || done.showSummary)
        assertTrue(done.showSuccessAnimation)
    }

    @Test
    fun `closing the summary ends the wait for its animation`() {
        val vm = openAlbum()
        vm.onSwipe(SwipeDecision.DELETE)
        vm.toggleSummary(true)
        stubApply(applyResult(toDelete = listOf("a1"), deletedAssets = listOf(a1)))
        vm.applyChanges()

        vm.toggleSummary(false)

        assertFalse(vm.uiState.value.isSyncing)
        assertTrue(vm.uiState.value.showSuccessAnimation)
    }

    @Test
    fun `a refused apply raises the permission signal`() {
        val vm = openAlbum()
        vm.onSwipe(SwipeDecision.ARCHIVE)
        stubApply(applyResult(failed = setOf(ApplySwipeDecisionsUseCase.SyncStep.entries.first()), permissionDenied = true))

        vm.applyChanges()

        assertEquals(SyncIssue.PERMISSION_DENIED, runBlocking { withTimeout(5_000.milliseconds) { vm.syncIssueSignal.first() } })
    }

    @Test
    fun `favourites that failed to sync are kept for the next try`() {
        val vm = openAlbum()
        vm.toggleFavoriteFor("a1")
        vm.toggleFavoriteFor("a2")
        stubApply(applyResult(failedFavoriteIds = setOf("a2")))

        vm.applyChanges()

        assertEquals(mapOf("a2" to true), vm.uiState.value.localFavorites)
    }

    @Test
    fun `a favorite that failed to sync is still sent after switching it off and on`() {
        val vm = openAlbum()
        // Not the current photo, whose value is read from the server again.
        vm.toggleFavoriteFor("a3")
        stubApply(applyResult(failedFavoriteIds = setOf("a3")))
        vm.applyChanges()

        vm.toggleFavoriteFor("a3")
        vm.toggleFavoriteFor("a3")

        assertEquals(mapOf("a3" to true), vm.uiState.value.localFavorites)
    }

    @Test
    fun `a crash while applying is reported and stops the spinner`() {
        val vm = openAlbum()
        coEvery {
            applyUseCase(any(), any(), any(), any(), any(), any(), any(), any())
        } throws IOException("server down")

        vm.applyChanges()

        assertEquals("server down", vm.uiState.value.error)
        assertFalse(vm.uiState.value.isSyncing)
    }

    @Test
    fun `deleted assets are also removed from the device when that is enabled`() {
        val uris = listOf(mockk<Uri>())
        val intent = mockk<PendingIntent>()
        every { localMediaRepository.isDeletionSupported } returns true
        coEvery { localMediaRepository.findLocalMediaUris(listOf(a1)) } returns uris
        coEvery { localMediaRepository.requestDeletion(uris, trash = false) } returns LocalDeleteRequest(intent, emptyList())
        val vm = openAlbum()
        swipeSettings.value = settings(syncLocalDeletion = true, trashLocalDeletion = false)
        vm.onSwipe(SwipeDecision.DELETE)
        stubApply(applyResult(toDelete = listOf("a1"), deletedAssets = listOf(a1)))

        vm.applyChanges()

        assertSame(intent, vm.uiState.value.localDeletePendingIntent)
        vm.onLocalDeleteResult(confirmed = true)
        assertNull(vm.uiState.value.localDeletePendingIntent)
    }

    @Test
    fun `local deletion is skipped where the device does not support it`() {
        every { localMediaRepository.isDeletionSupported } returns false
        val vm = openAlbum()
        swipeSettings.value = settings(syncLocalDeletion = true)
        vm.onSwipe(SwipeDecision.DELETE)
        stubApply(applyResult(toDelete = listOf("a1"), deletedAssets = listOf(a1)))

        vm.applyChanges()

        coVerify(exactly = 0) { localMediaRepository.findLocalMediaUris(any()) }
        assertNull(vm.uiState.value.localDeletePendingIntent)
    }

    @Test
    fun `accepting a per-file consent continues with the remaining files`() {
        val first = mockk<Uri>()
        val second = mockk<Uri>()
        val firstIntent = mockk<PendingIntent>()
        val secondIntent = mockk<PendingIntent>()
        every { localMediaRepository.isDeletionSupported } returns true
        coEvery { localMediaRepository.findLocalMediaUris(any()) } returns listOf(first, second)
        coEvery { localMediaRepository.requestDeletion(listOf(first, second), any()) } returns
            LocalDeleteRequest(firstIntent, listOf(first, second))
        val vm = openAlbum()
        swipeSettings.value = settings(syncLocalDeletion = true)
        vm.onSwipe(SwipeDecision.DELETE)
        stubApply(applyResult(toDelete = listOf("a1"), deletedAssets = listOf(a1)))
        vm.applyChanges()
        assertSame(firstIntent, vm.uiState.value.localDeletePendingIntent)

        // Accepting retries every remaining file; here the second one then needs its own consent.
        coEvery { localMediaRepository.requestDeletion(listOf(first, second), any()) } returns
            LocalDeleteRequest(secondIntent, listOf(second))
        vm.onLocalDeleteResult(confirmed = true)
        assertSame(secondIntent, vm.uiState.value.localDeletePendingIntent)

        // Declining stops: nothing more is asked.
        vm.onLocalDeleteResult(confirmed = false)
        assertNull(vm.uiState.value.localDeletePendingIntent)
        coVerify(exactly = 0) { localMediaRepository.requestDeletion(listOf(second), any()) }
    }

    @Test
    fun `local deletion is left alone when it is switched off`() {
        val vm = openAlbum()
        vm.onSwipe(SwipeDecision.DELETE)
        stubApply(applyResult(toDelete = listOf("a1"), deletedAssets = listOf(a1)))

        vm.applyChanges()

        coVerify(exactly = 0) { localMediaRepository.findLocalMediaUris(any()) }
        assertNull(vm.uiState.value.localDeletePendingIntent)
    }

    @Test
    fun `a failure while finding local files does not fail the apply`() {
        coEvery { localMediaRepository.findLocalMediaUris(any()) } throws SecurityException("no permission")
        val vm = openAlbum()
        swipeSettings.value = settings(syncLocalDeletion = true)
        vm.onSwipe(SwipeDecision.DELETE)
        stubApply(applyResult(toDelete = listOf("a1"), deletedAssets = listOf(a1)))

        vm.applyChanges()

        assertNull(vm.uiState.value.error)
        assertNull(vm.uiState.value.localDeletePendingIntent)
        assertFalse(vm.uiState.value.isSyncing)
    }

    // --- photos of other accounts ---

    @Test
    fun `another account's photo is named and rated as its owner, but not added to albums`() {
        otherOwners.names.value = mapOf("o2" to "Bea")
        assets = listOf(a1.copy(ownerId = "o2"), a2)
        val vm = openAlbum()

        assertEquals("Bea", vm.uiState.value.otherOwnerName(assets[0]))
        assertNull(vm.uiState.value.otherOwnerName(assets[1]))

        vm.rateCurrentAsset(4) { _, _, _ -> }
        coVerify { assetRepository.updateAssets(listOf("a1"), rating = 4, ownerId = "o2") }

        assertFalse(vm.addCurrentAssetToAlbum(album) { _, _, _ -> })
        vm.createAlbumWithCurrentAsset("New") { _, _, _ -> }
        coVerify(exactly = 0) { albumRepository.addAssetToAlbum(any(), any()) }
        coVerify(exactly = 0) { albumRepository.createAlbum(any(), any()) }
        runBlocking { withTimeout(1_000.milliseconds) { vm.albumAddRefusedSignal.first() } }
    }
}
