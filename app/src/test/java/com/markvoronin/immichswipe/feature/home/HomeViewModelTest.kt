package com.markvoronin.immichswipe.feature.home

import com.markvoronin.immichswipe.core.AppTheme
import com.markvoronin.immichswipe.core.ConnectionStatus
import com.markvoronin.immichswipe.core.PlaybackBehavior
import com.markvoronin.immichswipe.core.SessionConfig
import com.markvoronin.immichswipe.core.SessionManager
import com.markvoronin.immichswipe.core.SortOrder
import com.markvoronin.immichswipe.data.local.dao.AlbumDecisionCount
import com.markvoronin.immichswipe.data.local.dao.DecisionCounts
import com.markvoronin.immichswipe.data.local.entity.SyncHistoryEntity
import com.markvoronin.immichswipe.data.local.entity.UserAccountEntity
import com.markvoronin.immichswipe.data.repository.AccountRepository
import com.markvoronin.immichswipe.data.repository.AlbumRepository
import com.markvoronin.immichswipe.data.repository.AssetRepository
import com.markvoronin.immichswipe.data.repository.RefinedAlbums
import com.markvoronin.immichswipe.data.repository.SessionRepository
import com.markvoronin.immichswipe.data.repository.SwipeDecisionRepository
import com.markvoronin.immichswipe.data.repository.UserRepository
import com.markvoronin.immichswipe.domain.model.Album
import com.markvoronin.immichswipe.domain.model.ApiKeyPermissions
import com.markvoronin.immichswipe.domain.model.User
import com.markvoronin.immichswipe.testutil.FakeOtherOwners
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()

    private val user = User(id = "u1", email = "a@b.c", name = "Ann")
    private val config = SessionConfig("https://photos.example.com", "key", "u1")
    private val rawAlbums = listOf(
        Album(id = "a1", albumName = "Trip", assetCount = 10, albumThumbnailAssetId = null),
        Album(id = "a2", albumName = "Pets", assetCount = 4, albumThumbnailAssetId = null)
    )
    private val refinedAlbums = rawAlbums.map { it.copy(assetCount = it.assetCount - 1) }

    private val sessionConfig = MutableStateFlow<SessionConfig?>(config)
    private val includeArchived = MutableStateFlow(false)
    private val hasUnseenNews = MutableStateFlow(false)
    private val accounts = MutableStateFlow<List<UserAccountEntity>>(emptyList())
    private val treatedCount = MutableStateFlow(0)
    private val unsyncedCount = MutableStateFlow(0)
    private val albumCounts = MutableStateFlow<List<AlbumDecisionCount>>(emptyList())
    private val history = MutableStateFlow<List<SyncHistoryEntity>>(emptyList())
    private val decisionCounts = MutableStateFlow(DecisionCounts(0, 0))

    private val sessionRepository = mockk<SessionRepository>(relaxed = true) {
        every { playbackBehavior } returns flowOf(PlaybackBehavior.IGNORE)
        every { themeMode } returns flowOf(AppTheme.DARK)
        every { includeArchived } returns this@HomeViewModelTest.includeArchived
        every { sortOrder } returns flowOf(SortOrder.SIZE_DESC)
        every { defaultLayoutGrid } returns flowOf(true)
        every { backupWarningShown } returns flowOf(false)
        every { hasUnseenNews } returns this@HomeViewModelTest.hasUnseenNews
    }
    private val albumRepository = mockk<AlbumRepository>(relaxed = true) {
        coEvery { getAlbumsRaw() } returns rawAlbums
        coEvery { refineAlbumCounts(rawAlbums, "u1", false) } returns RefinedAlbums(refinedAlbums)
        coEvery { refineAlbumCounts(rawAlbums, "u1", true) } returns RefinedAlbums(rawAlbums)
    }
    private val swipeDecisionRepository = mockk<SwipeDecisionRepository>(relaxed = true) {
        every { getGlobalUniqueTreatedCount("u1") } returns treatedCount
        every { getGlobalUnsyncedCount("u1") } returns unsyncedCount
        every { getAllAlbumDecisionCounts("u1") } returns albumCounts
        every { getSyncHistory("u1") } returns history
        every { getDecisionCounts("u1") } returns decisionCounts
    }
    private val assetRepository = mockk<AssetRepository>(relaxed = true) {
        coEvery { getTotalAssetCount(any()) } returns Result.success(100)
        coEvery { getOrphansCount(any()) } returns Result.success(7)
        coEvery { getDuplicatesCount() } returns Result.success(3)
    }
    private val accountRepository = mockk<AccountRepository>(relaxed = true) {
        every { allAccounts } returns accounts
    }
    private val otherOwners = FakeOtherOwners(emptyMap())
    private val userRepository = mockk<UserRepository>(relaxed = true) {
        coEvery { getCurrentUser() } returns user
    }
    private val sessionManager = mockk<SessionManager>(relaxed = true) {
        every { this@mockk.sessionConfig } returns this@HomeViewModelTest.sessionConfig
        every { connectionStatus } returns MutableStateFlow(ConnectionStatus())
        every { getUserId() } returns "u1"
    }

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    /** Builds the view model and lets its initial load, including the minimum refresh time, finish. */
    private fun createViewModel(): HomeViewModel {
        val vm = HomeViewModel(
            sessionRepository, albumRepository, swipeDecisionRepository,
            assetRepository, accountRepository, userRepository, sessionManager, otherOwners
        )
        dispatcher.scheduler.advanceUntilIdle()
        return vm
    }

    private fun account(id: String) = UserAccountEntity(
        userId = id, baseUrl = "https://$id.example.com", apiKey = "k$id",
        userName = "Name $id", userEmail = "$id@example.com", avatarColor = "blue", lastActive = 5L
    )

    private fun syncEntry(timestamp: Long, deleted: Int = 0, bytes: Long = 0, locked: Int = 0, kept: Int = 0, archived: Int = 0) =
        SyncHistoryEntity(
            userId = "u1", timestamp = timestamp, deletedCount = deleted,
            bytesSaved = bytes, lockedCount = locked, keptCount = kept, archivedCount = archived
        )

    @Test
    fun `albums with nothing to sort are mirrored into the state`() {
        every { sessionRepository.nothingToSortAlbumIds("u1") } returns flowOf(setOf("a2"))

        assertEquals(setOf("a2"), createViewModel().uiState.value.nothingToSortAlbumIds)
    }

    @Test
    fun `settings are mirrored into the state`() {
        val state = createViewModel().uiState.value

        assertEquals(PlaybackBehavior.IGNORE, state.playbackBehavior)
        assertEquals(AppTheme.DARK, state.themeMode)
        assertEquals(SortOrder.SIZE_DESC, state.sortOrder)
        assertTrue(state.isGridView)
        assertTrue(state.showBackupWarning)
        assertEquals(config.baseUrl, state.baseUrl)
    }

    @Test
    fun `the user and albums are loaded once the session is known`() {
        val state = createViewModel().uiState.value

        assertEquals(user, state.user)
        assertEquals(100, state.allAssetsCount)
        assertEquals(7, state.orphansCount)
        assertEquals(3, state.duplicatesCount)
        assertFalse(state.isLoading)
        assertFalse(state.isRefreshing)
        assertNull(state.error)
    }

    @Test
    fun `starting the screen loads everything once`() {
        createViewModel()

        coVerify(exactly = 1) { userRepository.getCurrentUser() }
        coVerify(exactly = 1) { albumRepository.getAlbumsRaw() }
        coVerify(exactly = 1) { assetRepository.getDuplicatesCount() }
    }

    @Test
    fun `an unchanged archived setting doesn't reload`() {
        createViewModel()
        includeArchived.value = false
        dispatcher.scheduler.advanceUntilIdle()

        coVerify(exactly = 1) { albumRepository.getAlbumsRaw() }
    }

    @Test
    fun `a newer load cancels the older one so its late albums are dropped`() {
        val vm = createViewModel()
        val slow = kotlinx.coroutines.CompletableDeferred<List<Album>>()
        coEvery { albumRepository.getAlbumsRaw() } coAnswers { slow.await() }
        vm.refreshAlbums()

        val newer = listOf(Album(id = "new", albumName = "New", assetCount = 1, albumThumbnailAssetId = null))
        coEvery { albumRepository.getAlbumsRaw() } returns newer
        coEvery { albumRepository.refineAlbumCounts(newer, any(), any()) } returns RefinedAlbums(newer)
        vm.refreshAlbums()
        slow.complete(rawAlbums)
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(newer, vm.uiState.value.albums)
        assertFalse(vm.uiState.value.isRefreshing)
    }

    @Test
    fun `the empty-list retry doesn't start while a load runs`() {
        val slow = kotlinx.coroutines.CompletableDeferred<List<Album>>()
        coEvery { albumRepository.getAlbumsRaw() } coAnswers { slow.await() }
        val vm = createViewModel()

        vm.refreshAlbumsOnReturn()
        slow.complete(rawAlbums)
        dispatcher.scheduler.advanceUntilIdle()

        coVerify(exactly = 1) { albumRepository.getAlbumsRaw() }
        assertFalse(vm.uiState.value.isRefreshing)
        assertFalse(vm.uiState.value.isLoading)
    }

    @Test
    fun `album counts are refined with the archived setting`() {
        assertEquals(refinedAlbums, createViewModel().uiState.value.albums)

        includeArchived.value = true
        assertEquals(rawAlbums, createViewModel().uiState.value.albums)
    }

    @Test
    fun `a refresh keeps the refined counts until the new ones are in`() {
        val vm = createViewModel()
        val slow = kotlinx.coroutines.CompletableDeferred<RefinedAlbums>()
        coEvery { albumRepository.refineAlbumCounts(any(), any(), any()) } coAnswers { slow.await() }

        vm.refreshAlbums()
        assertEquals(refinedAlbums, vm.uiState.value.albums)

        slow.complete(RefinedAlbums(rawAlbums))
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(rawAlbums, vm.uiState.value.albums)
    }

    @Test
    fun `albums with only other people's photos are recorded when that changed`() {
        every { sessionRepository.nothingToSortAlbumIds("u1") } returns flowOf(setOf("a2", "a3"))
        coEvery { albumRepository.refineAlbumCounts(any(), any(), any()) } returns
            RefinedAlbums(refinedAlbums, nothingToSort = mapOf("a1" to true, "a2" to false, "a3" to true))

        createViewModel()

        coVerify(exactly = 1) { sessionRepository.setNothingToSort("u1", "a1", true) }
        coVerify(exactly = 1) { sessionRepository.setNothingToSort("u1", "a2", false) }
        coVerify(exactly = 0) { sessionRepository.setNothingToSort("u1", "a3", any()) }
    }

    @Test
    fun `finished albums are counted once the albums have loaded`() {
        val slow = kotlinx.coroutines.CompletableDeferred<List<Album>>()
        coEvery { albumRepository.getAlbumsRaw() } coAnswers { slow.await() }
        albumCounts.value = listOf(AlbumDecisionCount("a2", totalCount = 3, unsyncedCount = 0))
        val vm = createViewModel()
        assertEquals(0, vm.uiState.value.stats.totalAlbums)

        slow.complete(rawAlbums)
        dispatcher.scheduler.advanceUntilIdle()

        // Three of the four photos in a2 are the user's own, and all three are sorted.
        assertEquals(2, vm.uiState.value.stats.totalAlbums)
        assertEquals(1, vm.uiState.value.stats.completedAlbums)
    }

    @Test
    fun `changing the archived setting reloads the albums with it`() {
        val vm = createViewModel()
        includeArchived.value = true
        dispatcher.scheduler.advanceUntilIdle()

        assertTrue(vm.uiState.value.includeArchived)
        coVerify { assetRepository.getTotalAssetCount(true) }
    }

    @Test
    fun `a failing user request is shown as an error`() {
        // Offline: the user and the album requests all fail, so the later refresh cannot clear the error.
        coEvery { userRepository.getCurrentUser() } throws IOException("offline")
        coEvery { albumRepository.getAlbumsRaw() } throws IOException("offline")
        val state = createViewModel().uiState.value

        assertEquals("offline", state.error)
        assertFalse(state.isLoading)
    }

    private fun forbidden() = HttpException(Response.error<Unit>(403, "".toResponseBody()))

    @Test
    fun `a refused load names the permissions the key lacks`() {
        coEvery { userRepository.getCurrentUser() } throws forbidden()
        coEvery { albumRepository.getAlbumsRaw() } throws forbidden()
        coEvery { userRepository.getApiKeyPermissions() } returns listOf("asset.read")
        val state = createViewModel().uiState.value

        assertEquals(ApiKeyPermissions.REQUIRED - "asset.read", state.missingPermissions)
        assertFalse(state.isLoading)
    }

    @Test
    fun `a refused load stays generic when the key's permissions can't be read`() {
        coEvery { userRepository.getCurrentUser() } throws forbidden()
        coEvery { albumRepository.getAlbumsRaw() } throws forbidden()
        coEvery { userRepository.getApiKeyPermissions() } returns null
        val state = createViewModel().uiState.value

        assertTrue(state.missingPermissions.isEmpty())
        assertTrue(state.error != null)
    }

    @Test
    fun `a failure that is not a refusal does not look up the key's permissions`() {
        coEvery { userRepository.getCurrentUser() } throws IOException("offline")
        coEvery { albumRepository.getAlbumsRaw() } throws IOException("offline")
        val state = createViewModel().uiState.value

        assertTrue(state.missingPermissions.isEmpty())
        coVerify(exactly = 0) { userRepository.getApiKeyPermissions() }
    }

    @Test
    fun `a retry that succeeds clears the missing permissions`() {
        coEvery { userRepository.getCurrentUser() } throws forbidden()
        coEvery { albumRepository.getAlbumsRaw() } throws forbidden()
        coEvery { userRepository.getApiKeyPermissions() } returns listOf("asset.read")
        val vm = createViewModel()
        assertTrue(vm.uiState.value.missingPermissions.isNotEmpty())

        coEvery { userRepository.getCurrentUser() } returns user
        coEvery { albumRepository.getAlbumsRaw() } returns rawAlbums
        vm.loadUser()
        dispatcher.scheduler.advanceUntilIdle()

        assertTrue(vm.uiState.value.missingPermissions.isEmpty())
        assertNull(vm.uiState.value.error)
    }

    @Test
    fun `a failing count keeps the previous number`() {
        val vm = createViewModel()
        coEvery { assetRepository.getTotalAssetCount(any()) } returns Result.failure(IOException("boom"))
        coEvery { assetRepository.getOrphansCount(any()) } returns Result.success(9)

        vm.refreshAlbums()
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(100, vm.uiState.value.allAssetsCount)
        assertEquals(9, vm.uiState.value.orphansCount)
        assertFalse(vm.uiState.value.isRefreshing)
    }

    @Test
    fun `a failing refresh stops the spinner and keeps the albums`() {
        val vm = createViewModel()
        coEvery { albumRepository.getAlbumsRaw() } throws IOException("boom")

        vm.refreshAlbums()
        dispatcher.scheduler.advanceUntilIdle()

        assertFalse(vm.uiState.value.isRefreshing)
        assertEquals(refinedAlbums, vm.uiState.value.albums)
    }

    private val user2 = User(id = "u2", email = "x@y.z", name = "Bob")
    private val config2 = SessionConfig("https://other.example.com", "key2", "u2")
    private val albums2 = listOf(Album(id = "b1", albumName = "Other", assetCount = 5, albumThumbnailAssetId = null))

    private fun stubSecondAccount() {
        coEvery { userRepository.getCurrentUser() } returns user2
        every { swipeDecisionRepository.getGlobalUniqueTreatedCount("u2") } returns MutableStateFlow(0)
        every { swipeDecisionRepository.getGlobalUnsyncedCount("u2") } returns MutableStateFlow(0)
        every { swipeDecisionRepository.getAllAlbumDecisionCounts("u2") } returns MutableStateFlow(emptyList())
        every { swipeDecisionRepository.getSyncHistory("u2") } returns MutableStateFlow(emptyList())
        every { swipeDecisionRepository.getDecisionCounts("u2") } returns MutableStateFlow(DecisionCounts(0, 0))
    }

    @Test
    fun `switching account drops the old albums while the new ones load`() {
        val vm = createViewModel()
        assertEquals(refinedAlbums, vm.uiState.value.albums)
        stubSecondAccount()
        val slow = kotlinx.coroutines.CompletableDeferred<List<Album>>()
        coEvery { albumRepository.getAlbumsRaw() } coAnswers { slow.await() }

        sessionConfig.value = config2

        val loading = vm.uiState.value
        assertEquals(config2.baseUrl, loading.baseUrl)
        assertEquals(user2, loading.user)
        assertTrue(loading.albums.isEmpty())
        // Nor the virtual albums, whose counts belong to the old account.
        assertTrue(loading.groupedAlbums.isEmpty())
        assertTrue(loading.isLoading)

        coEvery { albumRepository.refineAlbumCounts(albums2, any(), any()) } returns RefinedAlbums(albums2)
        slow.complete(albums2)
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(albums2, vm.uiState.value.albums)
        assertFalse(vm.uiState.value.isLoading)
    }

    @Test
    fun `a late answer for the old account never reaches the new one`() {
        val oldAnswer = kotlinx.coroutines.CompletableDeferred<List<Album>>()
        coEvery { albumRepository.getAlbumsRaw() } coAnswers { oldAnswer.await() }
        val vm = createViewModel()
        assertTrue(vm.uiState.value.isLoading)

        stubSecondAccount()
        coEvery { albumRepository.getAlbumsRaw() } returns albums2
        coEvery { albumRepository.refineAlbumCounts(albums2, any(), any()) } returns RefinedAlbums(albums2)
        sessionConfig.value = config2
        dispatcher.scheduler.advanceUntilIdle()
        oldAnswer.complete(rawAlbums)
        dispatcher.scheduler.advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(albums2, state.albums)
        assertEquals(user2, state.user)
        assertFalse(state.isLoading)
    }

    @Test
    fun `switching account clears the old treated counts`() {
        val vm = createViewModel()
        treatedCount.value = 12
        albumCounts.value = listOf(AlbumDecisionCount("a1", totalCount = 8, unsyncedCount = 2))
        assertEquals(8, vm.uiState.value.albumTreatedCounts["a1"])
        stubSecondAccount()

        sessionConfig.value = config2
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(mapOf(Album.VIRTUAL_ALL_ID to 0), vm.uiState.value.albumTreatedCounts)
    }

    @Test
    fun `changing the archived setting while loading replaces the running load`() {
        val slow = kotlinx.coroutines.CompletableDeferred<List<Album>>()
        coEvery { albumRepository.getAlbumsRaw() } coAnswers { slow.await() }
        val vm = createViewModel()
        assertTrue(vm.uiState.value.isLoading)

        coEvery { albumRepository.getAlbumsRaw() } returns rawAlbums
        includeArchived.value = true
        dispatcher.scheduler.advanceUntilIdle()
        slow.complete(emptyList())
        dispatcher.scheduler.advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue(state.includeArchived)
        assertEquals(rawAlbums, state.albums)
        assertFalse(state.isLoading)
        assertFalse(state.isRefreshing)
        coVerify { assetRepository.getTotalAssetCount(true) }
    }

    @Test
    fun `logging out of the session clears the user and albums`() {
        val vm = createViewModel()
        sessionConfig.value = null
        dispatcher.scheduler.advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals("", state.baseUrl)
        assertNull(state.user)
        assertTrue(state.albums.isEmpty())
        assertEquals(mapOf(Album.VIRTUAL_ALL_ID to 0), state.albumTreatedCounts)
    }

    @Test
    fun `treated counts per album include the global count for all photos`() {
        val vm = createViewModel()
        treatedCount.value = 12
        unsyncedCount.value = 5
        albumCounts.value = listOf(AlbumDecisionCount("a1", totalCount = 8, unsyncedCount = 2))

        val state = vm.uiState.value
        assertEquals(mapOf("a1" to 8, Album.VIRTUAL_ALL_ID to 12), state.albumTreatedCounts)
        assertEquals(mapOf("a1" to 2, Album.VIRTUAL_ALL_ID to 5), state.albumUnsyncedChanges)
    }

    @Test
    fun `stats take deleted and locked from the history and kept and archived from the decisions`() {
        val vm = createViewModel()
        val now = System.currentTimeMillis()
        val twoWeeksAgo = now - 14 * 24 * 60 * 60 * 1000L
        decisionCounts.value = DecisionCounts(keptCount = 3, archivedCount = 1)
        history.value = listOf(
            syncEntry(now, deleted = 2, bytes = 1000, kept = 4, archived = 1, locked = 1),
            syncEntry(twoWeeksAgo, deleted = 5, bytes = 9000, kept = 6)
        )

        val stats = vm.uiState.value.stats
        assertEquals(7, stats.totalDeleted)
        assertEquals(10_000L, stats.totalBytesSaved)
        assertEquals(3, stats.totalKept)
        assertEquals(1, stats.totalArchived)
        assertEquals(1, stats.totalLocked)
        assertEquals(12, stats.totalSwiped)
        assertEquals(2, stats.weeklyDeleted)
        assertEquals(1000L, stats.weeklyBytesSaved)
    }

    @Test
    fun `saved accounts are listed for the profile popup`() {
        val vm = createViewModel()
        accounts.value = listOf(account("u1"), account("u2"))

        val saved = vm.uiState.value.savedAccounts
        assertEquals(listOf("u1", "u2"), saved.map { it.userId })
        assertEquals("Name u2", saved[1].userName)
    }

    @Test
    fun `picking an album opens the swipe tab and remembers where it came from`() {
        val vm = createViewModel()
        vm.onAlbumSelected(rawAlbums[0])

        val state = vm.uiState.value
        assertEquals(rawAlbums[0], state.selectedAlbum)
        assertEquals(HomeTab.SWIPE, state.currentTab)
        assertEquals(HomeTab.HOME, state.previousTab)
    }

    @Test
    fun `popups, search and categories are plain state toggles`() {
        val vm = createViewModel()

        vm.toggleProfilePopup(true)
        vm.toggleStatsPopup(true)
        vm.onSearchQueryChanged("trip")
        val open = vm.uiState.value
        assertTrue(open.showProfilePopup && open.showStatsPopup)
        assertEquals("trip", open.searchQuery)

        vm.toggleCategory(AlbumStatus.COMPLETED)
        assertFalse(AlbumStatus.COMPLETED in vm.uiState.value.collapsedCategories)
        vm.toggleCategory(AlbumStatus.COMPLETED)
        assertTrue(AlbumStatus.COMPLETED in vm.uiState.value.collapsedCategories)
    }

    private fun selected(vm: HomeViewModel) = vm.uiState.value.selectedAlbums.map { it.id }

    /** Selects the first album and confirms deleting it. */
    private fun deleteFirstAlbum(vm: HomeViewModel) {
        vm.toggleAlbumSelection(rawAlbums[0])
        vm.requestAlbumDeletion()
        vm.deleteSelectedAlbums()
        dispatcher.scheduler.advanceUntilIdle()
    }

    private fun serverHasOnlySecondAlbum() {
        coEvery { albumRepository.getAlbumsRaw() } returns rawAlbums.drop(1)
        coEvery { albumRepository.refineAlbumCounts(any(), any(), any()) } returns RefinedAlbums(rawAlbums.drop(1))
    }

    @Test
    fun `albums are selected and deselected but not other people's or smart collections`() {
        coEvery { albumRepository.refineAlbumCounts(rawAlbums, "u1", false) } returns
            RefinedAlbums(listOf(rawAlbums[0].copy(ownerId = "u1"), rawAlbums[1].copy(ownerId = "u2")))
        val vm = createViewModel()
        val (mine, theirs) = vm.uiState.value.albums

        vm.toggleAlbumSelection(theirs)
        vm.toggleAlbumSelection(mine.copy(id = Album.VIRTUAL_ALL_ID))
        assertTrue(vm.uiState.value.selectedAlbumIds.isEmpty())

        vm.toggleAlbumSelection(mine)
        assertEquals(listOf("a1"), selected(vm))
        vm.toggleAlbumSelection(mine)
        assertTrue(vm.uiState.value.selectedAlbumIds.isEmpty())
    }

    @Test
    fun `nothing is deleted before the dialog is confirmed`() {
        val vm = createViewModel()
        vm.toggleAlbumSelection(rawAlbums[0])
        vm.deleteSelectedAlbums()
        vm.requestAlbumDeletion()
        vm.dismissAlbumDeletion()
        dispatcher.scheduler.advanceUntilIdle()

        assertNull(vm.uiState.value.albumDeletion)
        assertEquals(listOf("a1"), selected(vm))
        coVerify(exactly = 0) { albumRepository.deleteAlbum(any()) }
    }

    @Test
    fun `only the selected albums are deleted`() {
        coEvery { albumRepository.deleteAlbum("a1") } returns Result.success(Unit)
        val vm = createViewModel()
        serverHasOnlySecondAlbum()
        deleteFirstAlbum(vm)

        val state = vm.uiState.value
        assertEquals(listOf("a2"), state.albums.map { it.id })
        assertNull(state.albumDeletion)
        assertTrue(state.selectedAlbumIds.isEmpty())
        coVerify(exactly = 1) { albumRepository.deleteAlbum("a1") }
        coVerify(exactly = 0) { albumRepository.deleteAlbum("a2") }
    }

    @Test
    fun `an album that can't be deleted stays selected and names the missing permission`() {
        val body = """{"message":"Missing required permission: album.delete"}""".toResponseBody()
        coEvery { albumRepository.deleteAlbum(any()) } returns
            Result.failure(HttpException(Response.error<Unit>(403, body)))
        val vm = createViewModel()
        deleteFirstAlbum(vm)

        assertEquals(AlbumDeletion(failed = true, missingPermission = "album.delete"), vm.uiState.value.albumDeletion)
        assertEquals(listOf("a1"), selected(vm))
        assertEquals(2, vm.uiState.value.albums.size)
    }

    @Test
    fun `an album that is gone although its request failed counts as deleted`() {
        coEvery { albumRepository.deleteAlbum("a1") } returns Result.failure(IOException("timeout"))
        val vm = createViewModel()
        serverHasOnlySecondAlbum()
        deleteFirstAlbum(vm)

        assertNull(vm.uiState.value.albumDeletion)
        assertEquals(listOf("a2"), vm.uiState.value.albums.map { it.id })
    }

    @Test
    fun `a virtual album can be renamed`() {
        val vm = createViewModel()
        vm.updateVirtualName("v", "Name")
        vm.updateVirtualName("v", "Renamed")

        assertEquals("Renamed", vm.uiState.value.virtualNames["v"])
    }

    @Test
    fun `starting and cancelling an extra login closes the profile popup`() {
        val vm = createViewModel()
        vm.toggleProfilePopup(true)

        vm.startAddAccount()
        assertTrue(vm.uiState.value.isLoggingInToAnotherAccount)
        assertFalse(vm.uiState.value.showProfilePopup)

        vm.cancelAddAccount()
        assertFalse(vm.uiState.value.isLoggingInToAnotherAccount)
    }

    @Test
    fun `logging in to another account closes the login page for good`() {
        val vm = createViewModel()
        vm.startAddAccount()

        sessionConfig.value = SessionConfig("https://u2.example.com", "ku2", "u2")
        dispatcher.scheduler.advanceUntilIdle()
        assertFalse(vm.uiState.value.isLoggingInToAnotherAccount)

        sessionConfig.value = config
        dispatcher.scheduler.advanceUntilIdle()
        assertFalse(vm.uiState.value.isLoggingInToAnotherAccount)
    }

    @Test
    fun `the layout toggle saves the opposite of the current layout`() {
        createViewModel().toggleLayoutMode()
        coVerify { sessionRepository.saveDefaultLayoutGrid(false) }
    }

    @Test
    fun `dismissing the backup warning is remembered`() {
        createViewModel().dismissBackupWarning()
        coVerify { sessionRepository.saveBackupWarningShown(true) }
    }

    @Test
    fun `logging out deletes the account and then ends the session`() {
        val vm = createViewModel()
        vm.onAlbumSelected(rawAlbums[0])
        vm.logout()

        coVerifyOrder {
            accountRepository.deleteAccount("u1")
            sessionRepository.clearSession()
        }
        assertEquals(HomeTab.HOME, vm.uiState.value.currentTab)
    }

    @Test
    fun `removing another account leaves the session alone`() {
        createViewModel().removeAccount("u2")

        coVerify { accountRepository.deleteAccount("u2") }
        coVerify(exactly = 0) { sessionRepository.clearSession() }
    }

    @Test
    fun `removing the current account logs out`() {
        createViewModel().removeAccount("u1")

        coVerify { accountRepository.deleteAccount("u1") }
        coVerify { sessionRepository.clearSession() }
    }

    @Test
    fun `switching account saves its session and marks it active`() {
        coEvery { accountRepository.getAccount("u2") } returns account("u2")
        createViewModel().switchAccount("u2")

        coVerify { accountRepository.updateLastActive("u2") }
        coVerify { sessionRepository.saveSession("https://u2.example.com", "ku2", "u2") }
    }

    @Test
    fun `switching account closes the profile popup`() {
        coEvery { accountRepository.getAccount("u2") } returns account("u2")
        val vm = createViewModel()
        vm.toggleProfilePopup(visible = true)
        vm.switchAccount("u2")

        assertFalse(vm.uiState.value.showProfilePopup)
    }

    @Test
    fun `switching to an unknown account does nothing`() {
        coEvery { accountRepository.getAccount("ghost") } returns null
        createViewModel().switchAccount("ghost")

        coVerify(exactly = 0) { sessionRepository.saveSession(any(), any(), any()) }
        coVerify(exactly = 0) { accountRepository.updateLastActive(any()) }
    }

    @Test
    fun `coming back after photos were changed updates the counts without showing a refresh`() {
        val vm = createViewModel()
        coEvery { assetRepository.getTotalAssetCount(any()) } returns Result.success(98)
        every { assetRepository.changeCount } returns 1

        vm.refreshAlbumsOnReturn()

        assertFalse(vm.uiState.value.isRefreshing)
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(98, vm.uiState.value.allAssetsCount)
    }

    @Test
    fun `coming back loads the counts once per change`() {
        val vm = createViewModel()
        every { albumRepository.changeCount } returns 1

        repeat(3) {
            vm.refreshAlbumsOnReturn()
            dispatcher.scheduler.advanceUntilIdle()
        }

        coVerify(exactly = 2) { albumRepository.getAlbumsRaw() }
    }

    @Test
    fun `a failed update of the counts is tried again on the next return`() {
        val vm = createViewModel()
        every { assetRepository.changeCount } returns 1
        coEvery { albumRepository.getAlbumsRaw() } throws IOException("offline")
        vm.refreshAlbumsOnReturn()
        dispatcher.scheduler.advanceUntilIdle()
        assertNull(vm.uiState.value.error)

        coEvery { albumRepository.getAlbumsRaw() } returns rawAlbums
        coEvery { assetRepository.getTotalAssetCount(any()) } returns Result.success(98)
        vm.refreshAlbumsOnReturn()
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(98, vm.uiState.value.allAssetsCount)
    }

    @Test
    fun `news shows after an update until it is closed`() = runTest(dispatcher) {
        hasUnseenNews.value = true
        val vm = createViewModel()
        assertTrue(vm.uiState.value.showWhatsNew)
        assertFalse(vm.uiState.value.withPastNews)

        vm.closeWhatsNew()

        assertFalse(vm.uiState.value.showWhatsNew)
        coVerify { sessionRepository.markNewsSeen() }
    }

    @Test
    fun `news waits for the albums, or for an error`() = runTest(dispatcher) {
        hasUnseenNews.value = true
        coEvery { albumRepository.getAlbumsRaw() } throws IOException("offline")

        assertTrue(createViewModel().uiState.value.showWhatsNew)
    }

    @Test
    fun `news that was seen only shows when it is asked for`() = runTest(dispatcher) {
        val vm = createViewModel()
        assertFalse(vm.uiState.value.showWhatsNew)

        vm.toggleProfilePopup(visible = true)
        vm.openWhatsNew()

        assertTrue(vm.uiState.value.showWhatsNew)
        assertTrue(vm.uiState.value.withPastNews)
        assertFalse(vm.uiState.value.showProfilePopup)
    }

    @Test
    fun `the albums reload and decisions that can't be sent are forgotten when the other owners change`() {
        otherOwners.names.value = mapOf("u2" to "Bea")
        createViewModel()
        coVerify(exactly = 1) { albumRepository.getAlbumsRaw() }
        coVerify(exactly = 1) { swipeDecisionRepository.forgetOthersPhotos("u1", setOf("u2")) }

        otherOwners.names.value = emptyMap()
        dispatcher.scheduler.advanceUntilIdle()

        coVerify(exactly = 2) { albumRepository.getAlbumsRaw() }
        coVerify(exactly = 1) { swipeDecisionRepository.forgetOthersPhotos("u1", emptySet()) }
    }
}
