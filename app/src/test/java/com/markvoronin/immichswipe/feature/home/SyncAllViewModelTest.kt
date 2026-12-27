package com.markvoronin.immichswipe.feature.home

import com.markvoronin.immichswipe.core.SessionConfig
import com.markvoronin.immichswipe.core.SessionManager
import com.markvoronin.immichswipe.data.local.entity.SwipeDecisionEntity
import com.markvoronin.immichswipe.data.repository.AssetRepository
import com.markvoronin.immichswipe.data.repository.LocalMediaRepository
import com.markvoronin.immichswipe.data.repository.SessionRepository
import com.markvoronin.immichswipe.data.repository.SwipeDecisionRepository
import com.markvoronin.immichswipe.domain.model.Asset
import com.markvoronin.immichswipe.domain.usecase.ApplySwipeDecisionsUseCase
import com.markvoronin.immichswipe.feature.swipe.SwipeDecision
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class SyncAllViewModelTest {

    private val rows = listOf(
        row("a", "album1", "DELETE", size = 10),
        row("b", "album2", "ARCHIVE"),
        row("c", "album3", "KEEP"),
        row("d", "album1", "DELETE", size = 5, isSynced = true)
    )

    private val pendingFavorites = MutableStateFlow<Map<String, Boolean>>(emptyMap())

    private val swipeDecisionRepository = mockk<SwipeDecisionRepository> {
        every { getPendingFavorites("u1") } returns pendingFavorites
        coEvery { removePendingFavorites(any(), any()) } returns Unit
        every { getGlobalUnsyncedCount("u1") } returns MutableStateFlow(3)
        coEvery { getAllDecisionsForUserRaw("u1") } returns rows
        coEvery { removeDecisions(any(), any()) } returns Unit
    }
    private val assetRepository = mockk<AssetRepository> {
        coEvery { getCachedAssetFiles(any(), any()) } returns emptyList()
        coEvery { deleteLocalAssets(any()) } returns Unit
    }
    private val applySwipeDecisions = mockk<ApplySwipeDecisionsUseCase>()
    private val sessionManager = mockk<SessionManager> {
        every { sessionConfig } returns MutableStateFlow(SessionConfig("https://photos.example.com", "key", "u1"))
    }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun row(id: String, album: String, decision: String, size: Long? = null, isSynced: Boolean = false) =
        SwipeDecisionEntity(id, album, "u1", decision, fileSize = size, isSynced = isSynced)

    private fun viewModel() = SyncAllViewModel(
        mockk<SessionRepository>(), swipeDecisionRepository, assetRepository,
        mockk<LocalMediaRepository> { every { isDeletionSupported } returns false },
        applySwipeDecisions, sessionManager
    )

    private fun stubSync(result: ApplySwipeDecisionsUseCase.ApplyResult) {
        coEvery { applySwipeDecisions(any(), any(), any(), any(), any(), any(), any(), any()) } returns result
    }

    @Test
    fun `the dialog counts only unsynced decisions`() {
        val viewModel = viewModel()

        viewModel.requestSync()

        assertEquals(PendingChanges(delete = 1, archive = 1, keep = 1), viewModel.uiState.value.pending)
    }

    @Test
    fun `sends the unsynced decisions of every album and closes the dialog`() {
        stubSync(ApplySwipeDecisionsUseCase.ApplyResult(toDelete = listOf("a"), toLock = emptyList()))
        val viewModel = viewModel()
        var refreshed = false

        viewModel.requestSync()
        viewModel.sync { refreshed = true }

        coVerify {
            applySwipeDecisions(
                "u1",
                emptyList(),
                mapOf("a" to SwipeDecision.DELETE, "b" to SwipeDecision.ARCHIVE, "c" to SwipeDecision.KEEP),
                emptyMap(),
                emptyMap(),
                1,
                10,
                0
            )
        }
        assertNull(viewModel.uiState.value.pending)
        assertEquals(true, refreshed)
    }

    @Test
    fun `counts and sends the favorites too`() {
        stubSync(ApplySwipeDecisionsUseCase.ApplyResult(toDelete = emptyList(), toLock = emptyList()))
        pendingFavorites.value = mapOf("c" to true, "x" to false)
        val viewModel = viewModel()

        viewModel.requestSync()
        assertEquals(PendingChanges(delete = 1, archive = 1, keep = 1, favorite = 2), viewModel.uiState.value.pending)
        viewModel.sync {}

        coVerify {
            applySwipeDecisions(any(), any(), any(), any(), mapOf("c" to true, "x" to false), any(), any(), any())
        }
    }

    @Test
    fun `drops the favorite of a photo gone from the server and sends the rest again`() {
        pendingFavorites.value = mapOf("x" to true)
        val failed = ApplySwipeDecisionsUseCase.ApplyResult(
            toDelete = emptyList(),
            toLock = emptyList(),
            failedSteps = setOf(ApplySwipeDecisionsUseCase.SyncStep.FAVORITES)
        )
        coEvery { applySwipeDecisions(any(), any(), any(), any(), any(), any(), any(), any()) } returnsMany listOf(
            failed,
            failed.copy(failedSteps = emptySet())
        )
        coEvery { assetRepository.getAssetDetail(any()) } answers { Asset(firstArg(), "u1", "", "IMAGE") }
        coEvery { assetRepository.getAssetDetail("x") } throws httpError(400)
        val viewModel = viewModel()

        viewModel.requestSync()
        viewModel.sync {}

        coVerify { swipeDecisionRepository.removePendingFavorites(listOf("x"), "u1") }
        assertNull(viewModel.uiState.value.error)
    }

    private fun httpError(code: Int) = HttpException(Response.error<Unit>(code, "".toResponseBody()))

    private fun failedDelete() = ApplySwipeDecisionsUseCase.ApplyResult(
        toDelete = emptyList(),
        toLock = emptyList(),
        failedSteps = setOf(ApplySwipeDecisionsUseCase.SyncStep.DELETE)
    )

    @Test
    fun `drops the decision on a photo gone from the server and sends the rest again`() {
        coEvery { applySwipeDecisions(any(), any(), any(), any(), any(), any(), any(), any()) } returnsMany listOf(
            failedDelete(),
            ApplySwipeDecisionsUseCase.ApplyResult(toDelete = emptyList(), toLock = emptyList())
        )
        coEvery { assetRepository.getAssetDetail("a") } throws httpError(400)
        coEvery { assetRepository.getAssetDetail("b") } returns Asset("b", "u1", "", "IMAGE")
        val viewModel = viewModel()

        viewModel.requestSync()
        viewModel.sync {}

        coVerify { swipeDecisionRepository.removeDecisions(listOf("a"), "u1") }
        coVerify(exactly = 2) { applySwipeDecisions(any(), any(), any(), any(), any(), any(), any(), any()) }
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun `keeps every decision when the server is failing for another reason`() {
        stubSync(failedDelete())
        coEvery { assetRepository.getAssetDetail(any()) } throws httpError(500)
        val viewModel = viewModel()

        viewModel.requestSync()
        viewModel.sync {}

        coVerify(exactly = 0) { swipeDecisionRepository.removeDecisions(any(), any()) }
        assertEquals(SyncAllError.FAILED, viewModel.uiState.value.error)
    }

    @Test
    fun `a failed step keeps the dialog open with the error`() {
        stubSync(
            ApplySwipeDecisionsUseCase.ApplyResult(
                toDelete = emptyList(),
                toLock = emptyList(),
                failedSteps = setOf(ApplySwipeDecisionsUseCase.SyncStep.DELETE),
                permissionDenied = true
            )
        )
        val viewModel = viewModel()

        viewModel.requestSync()
        viewModel.sync {}

        assertEquals(SyncAllError.PERMISSION_DENIED, viewModel.uiState.value.error)
        assertEquals(1, viewModel.uiState.value.pending?.delete)
    }
}
