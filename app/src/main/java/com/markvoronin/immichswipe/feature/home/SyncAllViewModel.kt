package com.markvoronin.immichswipe.feature.home

import android.app.PendingIntent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.markvoronin.immichswipe.core.AppLogger
import com.markvoronin.immichswipe.core.SessionManager
import com.markvoronin.immichswipe.core.util.rethrowIfCancelled
import com.markvoronin.immichswipe.data.local.entity.SwipeDecisionEntity
import com.markvoronin.immichswipe.data.repository.AssetRepository
import com.markvoronin.immichswipe.data.repository.LocalMediaRepository
import com.markvoronin.immichswipe.data.repository.SessionRepository
import com.markvoronin.immichswipe.data.repository.SwipeDecisionRepository
import com.markvoronin.immichswipe.domain.model.Asset
import com.markvoronin.immichswipe.domain.usecase.ApplySwipeDecisionsUseCase
import com.markvoronin.immichswipe.feature.swipe.SwipeDecision
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject

private const val HTTP_BAD_REQUEST = 400

/** What "Sync all" is about to send, shown before the user confirms. */
data class PendingChanges(
    val delete: Int = 0,
    val archive: Int = 0,
    val lock: Int = 0,
    val keep: Int = 0,
    val favorite: Int = 0
)

enum class SyncAllError { FAILED, PERMISSION_DENIED }

data class SyncAllUiState(
    val unsyncedCount: Int = 0,
    // Non-null while the confirmation dialog is open.
    val pending: PendingChanges? = null,
    val isSyncing: Boolean = false,
    val error: SyncAllError? = null,
    val localDeleteIntent: PendingIntent? = null
)

/** Sends every unsynced decision and favorite of the signed-in account, whichever album it was made in. */
@HiltViewModel
class SyncAllViewModel @Inject constructor(
    private val sessionRepository: SessionRepository,
    private val swipeDecisionRepository: SwipeDecisionRepository,
    private val assetRepository: AssetRepository,
    private val localMediaRepository: LocalMediaRepository,
    private val applySwipeDecisions: ApplySwipeDecisionsUseCase,
    private val sessionManager: SessionManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(SyncAllUiState())
    val uiState: StateFlow<SyncAllUiState> = _uiState.asStateFlow()

    // Android 10 asks for consent file by file, so the files left over are kept between requests.
    private var remainingLocalDeletes: List<Uri> = emptyList()

    init {
        @OptIn(ExperimentalCoroutinesApi::class)
        viewModelScope.launch {
            sessionManager.sessionConfig
                .map { it?.userId }
                .distinctUntilChanged()
                .flatMapLatest { userId ->
                    if (userId == null) flowOf(0) else swipeDecisionRepository.getGlobalUnsyncedCount(userId)
                }
                .collect { count -> _uiState.update { it.copy(unsyncedCount = count) } }
        }
    }

    fun requestSync() {
        val userId = sessionManager.sessionConfig.value?.userId ?: return
        viewModelScope.launch {
            val decisions = unsyncedDecisions(userId).values
            val favorites = pendingFavorites(userId)
            _uiState.update {
                it.copy(
                    pending = PendingChanges(
                        delete = decisions.count { d -> d == SwipeDecision.DELETE },
                        archive = decisions.count { d -> d == SwipeDecision.ARCHIVE },
                        lock = decisions.count { d -> d == SwipeDecision.LOCK },
                        keep = decisions.count { d -> d == SwipeDecision.KEEP },
                        favorite = favorites.size
                    ),
                    error = null
                )
            }
        }
    }

    fun dismiss() {
        _uiState.update { if (it.isSyncing) it else it.copy(pending = null, error = null) }
    }

    // Room, the network and MediaStore each fail in their own way; any of them must end the spinner.
    @Suppress("TooGenericExceptionCaught")
    fun sync(onSynced: () -> Unit) {
        if (_uiState.value.isSyncing) return
        val userId = sessionManager.sessionConfig.value?.userId ?: return
        _uiState.update { it.copy(isSyncing = true, error = null) }
        viewModelScope.launch {
            var error: SyncAllError? = null
            var localDelete: PendingIntent? = null
            try {
                var result = send(userId)
                val deleted = result.deletedAssets.toMutableList()
                // One photo that is gone from the server gets the whole batch refused, every time.
                // Drop the decisions on such photos and send the rest again.
                if (result.hasFailures && !result.permissionDenied && dropUnreachable(userId)) {
                    result = send(userId)
                    deleted += result.deletedAssets
                }
                if (result.hasFailures) {
                    error = if (result.permissionDenied) SyncAllError.PERMISSION_DENIED else SyncAllError.FAILED
                }
                localDelete = requestLocalDeletion(deleted)
            } catch (e: Exception) {
                e.rethrowIfCancelled()
                AppLogger.e("SyncAllViewModel", "Sync all failed: ${e.message}", e)
                error = SyncAllError.FAILED
            }
            _uiState.update {
                it.copy(
                    isSyncing = false,
                    // Stays open to show what went wrong.
                    pending = it.pending.takeIf { error != null },
                    error = error,
                    localDeleteIntent = localDelete
                )
            }
            onSynced()
        }
    }

    private suspend fun send(userId: String): ApplySwipeDecisionsUseCase.ApplyResult {
        val rows = unsyncedRows(userId)
        val decisions = rows.associate { it.assetId to it.toDecision() }
        val toDelete = decisions.filterValues { it == SwipeDecision.DELETE }.keys
        // Read before the sync: deleting on the server also clears these from the cache.
        val deletedFiles = assetRepository.getCachedAssetFiles(toDelete.toList(), userId)
        return applySwipeDecisions(
            userId = userId,
            currentAssets = deletedFiles,
            decisions = decisions,
            localRotations = emptyMap(),
            localFavorites = pendingFavorites(userId),
            deletedCount = toDelete.size,
            deletedSize = rows.filter { it.assetId in toDelete }.sumOf { it.fileSize ?: 0L },
            lockedCount = decisions.values.count { it == SwipeDecision.LOCK }
        )
    }

    /**
     * Forgets the pending decisions and favorites on photos this account can no longer change: deleted from the server,
     * or someone else's. Returns whether there were any.
     */
    private suspend fun dropUnreachable(userId: String): Boolean {
        val candidates = unsyncedDecisions(userId).filterValues { it != SwipeDecision.KEEP }.keys + pendingFavorites(userId).keys
        val unreachable = mutableListOf<String>()
        for (id in candidates) {
            val gone = isUnreachable(id, userId) ?: break
            if (gone) unreachable += id
        }
        if (unreachable.isEmpty()) return false
        AppLogger.w("SyncAllViewModel", "Dropping decisions on ${unreachable.size} unreachable photos")
        swipeDecisionRepository.removeDecisions(unreachable, userId)
        swipeDecisionRepository.removePendingFavorites(unreachable, userId)
        assetRepository.deleteLocalAssets(unreachable)
        return true
    }

    // Null when the server can't be asked, which says nothing about the photo: keep the decision.
    private suspend fun isUnreachable(assetId: String, userId: String): Boolean? =
        try {
            val ownerId = assetRepository.getAssetDetail(assetId).ownerId
            ownerId != userId && !assetRepository.canSortPhotosOf(ownerId, userId)
        } catch (e: HttpException) {
            // Immich answers 400 for a photo that doesn't exist or isn't accessible.
            if (e.code() == HTTP_BAD_REQUEST) true else null
        } catch (e: IOException) {
            AppLogger.w("SyncAllViewModel", "Could not check a refused photo: ${e.message}")
            null
        }

    fun onLocalDeleteResult(confirmed: Boolean) {
        _uiState.update { it.copy(localDeleteIntent = null) }
        val remaining = remainingLocalDeletes
        remainingLocalDeletes = emptyList()
        if (!confirmed || remaining.isEmpty()) return
        viewModelScope.launch {
            val trash = sessionRepository.trashLocalDeletion.first()
            val request = localMediaRepository.requestDeletion(remaining, trash) ?: return@launch
            remainingLocalDeletes = request.remaining
            _uiState.update { it.copy(localDeleteIntent = request.intent) }
        }
    }

    /** Removes the device copies of the deleted photos too, when the user turned that setting on. */
    @Suppress("TooGenericExceptionCaught")
    private suspend fun requestLocalDeletion(deleted: List<Asset>): PendingIntent? {
        if (deleted.isEmpty() || !localMediaRepository.isDeletionSupported) return null
        return try {
            if (!sessionRepository.syncLocalDeletion.first()) return null
            val uris = localMediaRepository.findLocalMediaUris(deleted)
            val trash = sessionRepository.trashLocalDeletion.first()
            val request = localMediaRepository.requestDeletion(uris, trash)
            remainingLocalDeletes = request?.remaining.orEmpty()
            request?.intent
        } catch (e: Exception) {
            e.rethrowIfCancelled()
            AppLogger.e("SyncAllViewModel", "Error resolving local media for deletion: ${e.message}", e)
            null
        }
    }

    private suspend fun pendingFavorites(userId: String): Map<String, Boolean> =
        swipeDecisionRepository.getPendingFavorites(userId).first()

    private suspend fun unsyncedRows(userId: String): List<SwipeDecisionEntity> =
        swipeDecisionRepository.getAllDecisionsForUserRaw(userId).filter { !it.isSynced }

    private suspend fun unsyncedDecisions(userId: String): Map<String, SwipeDecision> =
        unsyncedRows(userId).associate { it.assetId to it.toDecision() }

    // An unknown value is treated as KEEP, the one decision that changes nothing on the server.
    private fun SwipeDecisionEntity.toDecision(): SwipeDecision =
        SwipeDecision.entries.firstOrNull { it.name == decision } ?: SwipeDecision.KEEP
}
