package com.markvoronin.immichswipe.feature.swipe

import androidx.annotation.VisibleForTesting
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.markvoronin.immichswipe.core.AppLogger
import com.markvoronin.immichswipe.core.SessionManager
import com.markvoronin.immichswipe.core.SortCategory
import com.markvoronin.immichswipe.core.SortOrder
import com.markvoronin.immichswipe.core.SwipeAction
import com.markvoronin.immichswipe.core.SwipeSettings
import com.markvoronin.immichswipe.core.util.rethrowIfCancelled
import com.markvoronin.immichswipe.core.util.runCatchingCancellable
import com.markvoronin.immichswipe.data.api.missingPermission
import com.markvoronin.immichswipe.data.repository.AlbumRepository
import com.markvoronin.immichswipe.data.repository.AssetBatch
import com.markvoronin.immichswipe.data.repository.AssetRepository
import com.markvoronin.immichswipe.data.repository.LocalMediaRepository
import com.markvoronin.immichswipe.data.repository.OtherOwners
import com.markvoronin.immichswipe.data.repository.SessionRepository
import com.markvoronin.immichswipe.data.repository.SwipeDecisionRepository
import com.markvoronin.immichswipe.domain.model.Album
import com.markvoronin.immichswipe.domain.model.Asset
import com.markvoronin.immichswipe.domain.model.ExifInfo
import com.markvoronin.immichswipe.domain.usecase.ApplySwipeDecisionsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

@HiltViewModel
class SwipeViewModel @Inject constructor(
    private val assetRepository: AssetRepository,
    private val sessionRepository: SessionRepository,
    private val swipeDecisionRepository: SwipeDecisionRepository,
    private val albumRepository: AlbumRepository,
    private val sessionManager: SessionManager,
    private val applySwipeDecisionsUseCase: ApplySwipeDecisionsUseCase,
    private val localMediaRepository: LocalMediaRepository,
    private val otherOwners: OtherOwners
) : ViewModel() {

    // Where the deck is sorted. Tests swap in their own dispatcher, so the sort doesn't finish on a real
    // background thread at a moment that depends on the machine's speed.
    @VisibleForTesting
    internal var sortDispatcher: CoroutineDispatcher = Dispatchers.Default

    private val _uiState = MutableStateFlow(SwipeUiState(isLoading = true))
    val uiState: StateFlow<SwipeUiState> = _uiState.asStateFlow()

    private var currentAlbum: Album? = null

    fun initAlbum(album: Album, userQuotaBytes: Long? = null) {
        val isSameAlbum = this.currentAlbum?.id == album.id
        val isSameCount = this.currentAlbum?.assetCount == album.assetCount

        if (isSameAlbum && isSameCount && allAssetsFoundFlow.value.isNotEmpty()) return

        this.currentAlbum = album
        _uiState.update {
            it.copy(
                albumName = album.albumName,
                albumId = album.id,
                userQuotaBytes = userQuotaBytes,
                remoteTotalCount = album.assetCount
            )
        }
        loadAssetsAndDecisions()
    }

    private var masterWorkPile: List<Asset> = emptyList()
    private val allAssetsFoundFlow = MutableStateFlow<List<Asset>>(emptyList())
    private val isAssetsLoadingFlow = MutableStateFlow(true)
    private val isFetchingAssetsFlow = MutableStateFlow(true)
    private var assetsJob: Job? = null
    private var sortingJob: Job? = null
    private var pendingJumpToFirstUnprocessed = false
    private var knownDbDecisionIds: Set<String> = emptySet()
    
    private val _downloadRequestChannel = Channel<Asset>(Channel.BUFFERED)
    val downloadRequestSignal = _downloadRequestChannel.receiveAsFlow()

    private val _shareRequestChannel = Channel<Asset>(Channel.BUFFERED)
    val shareRequestSignal = _shareRequestChannel.receiveAsFlow()

    private val _syncIssueChannel = Channel<SyncIssue>(Channel.BUFFERED)
    val syncIssueSignal = _syncIssueChannel.receiveAsFlow()

    // An album was picked for another account's photo, which only its owner can add to albums.
    private val _albumAddRefusedChannel = Channel<Unit>(Channel.BUFFERED)
    val albumAddRefusedSignal = _albumAddRefusedChannel.receiveAsFlow()

    // Assets whose server image changed (a rotation was saved): the screen drops their cached images.
    private val _imagesChangedChannel = Channel<Set<String>>(Channel.BUFFERED)
    val imagesChangedSignal = _imagesChangedChannel.receiveAsFlow()

    // Every decision write goes through this queue: one consumer runs them in the order the user acted, so a
    // swipe followed by a quick undo can't reach the database the other way round.
    private val decisionWrites = Channel<suspend () -> Unit>(Channel.UNLIMITED)

    // Favorite writes and syncs still running. Until they are done, the screen is ahead of the database.
    private val favoriteChangesRunning = MutableStateFlow(0)

    init {
        observeSettings()
        observeSession()
        viewModelScope.launch { for (write in decisionWrites) write() }
    }

    /**
     * Queues [write] behind the earlier decision writes. The account is read now, at the moment of the
     * action, so a write queued before an account switch can't land in the new account. Returns null (and
     * queues nothing) when nobody is signed in; the result completes when the write has run.
     */
    private fun queueDecisionWrite(write: suspend (userId: String) -> Unit): CompletableDeferred<Unit>? {
        val userId = sessionManager.sessionConfig.value?.userId ?: return null
        val done = CompletableDeferred<Unit>()
        decisionWrites.trySend {
            try {
                write(userId)
                done.complete(Unit)
            } catch (e: Exception) {
                e.rethrowIfCancelled()
                AppLogger.e("SwipeViewModel", "Could not save a decision change", e)
                done.completeExceptionally(e)
            }
        }
        return done
    }

    private fun observeSession() {
        viewModelScope.launch {
            sessionManager.sessionConfig.collect { config ->
                _uiState.update { it.copy(
                    baseUrl = config?.baseUrl ?: "",
                ) }
            }
        }
        viewModelScope.launch {
            sessionManager.connectionStatus.collect { status ->
                _uiState.update { it.copy(connectionStatus = status) }
            }
        }
    }

    private fun observeSettings() {
        viewModelScope.launch {
            sessionRepository.swipeSettings.collect { applySettings(it) }
        }
        viewModelScope.launch {
            sessionRepository.immichOpenMode.collect { mode ->
                _uiState.update { it.copy(immichOpenMode = mode) }
            }
        }
        viewModelScope.launch {
            sessionRepository.immichLongPressWeb.collect { enabled ->
                _uiState.update { it.copy(immichLongPressWeb = enabled) }
            }
        }
        viewModelScope.launch {
            sessionRepository.showAddToAlbumButton.collect { show ->
                _uiState.update { it.copy(showAddToAlbumButton = show) }
            }
        }
        viewModelScope.launch {
            sessionRepository.showToolbarLabels.collect { show ->
                _uiState.update { it.copy(showToolbarLabels = show) }
            }
        }
        viewModelScope.launch {
            sessionRepository.showTimeline.collect { show ->
                _uiState.update { it.copy(showTimeline = show) }
            }
        }
        viewModelScope.launch {
            sessionRepository.toolbarButtonOrder.collect { order ->
                _uiState.update { it.copy(toolbarButtonOrder = order) }
            }
        }
        viewModelScope.launch {
            sessionRepository.buttonStackOrientation.collect { orientation ->
                _uiState.update { it.copy(buttonStackOrientation = orientation) }
            }
        }
        viewModelScope.launch {
            sessionRepository.buttonStackStyle.collect { style ->
                _uiState.update { it.copy(buttonStackStyle = style) }
            }
        }
        viewModelScope.launch {
            sessionRepository.buttonVisibility.collect { visibility ->
                _uiState.update { it.copy(buttonVisibility = visibility) }
            }
        }
        viewModelScope.launch {
            sessionRepository.actionButtonSize.collect { percent ->
                _uiState.update { it.copy(actionButtonSize = percent) }
            }
        }
        viewModelScope.launch {
            sessionRepository.hasCompletedSwipeTutorial.collect { completed ->
                _uiState.update { it.copy(hasCompletedSwipeTutorial = completed) }
            }
        }
        viewModelScope.launch {
            sessionRepository.doubleTapEnabled.collect { enabled ->
                _uiState.update { it.copy(doubleTapEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            sessionRepository.doubleTapAction.collect { action ->
                _uiState.update { it.copy(doubleTapAction = action) }
            }
        }
        viewModelScope.launch {
            sessionRepository.swipeLeftAction.collect { action ->
                _uiState.update { it.copy(swipeLeftAction = action) }
            }
        }
        viewModelScope.launch {
            sessionRepository.swipeRightAction.collect { action ->
                _uiState.update { it.copy(swipeRightAction = action) }
            }
        }
        viewModelScope.launch {
            sessionRepository.swipeUpAction.collect { action ->
                _uiState.update { it.copy(swipeUpAction = action) }
            }
        }
        viewModelScope.launch {
            sessionRepository.infoButtonPosition.collect { pos ->
                _uiState.update { it.copy(infoButtonPosition = pos) }
            }
        }
        viewModelScope.launch {
            sessionRepository.showInfoButton.collect { show ->
                _uiState.update { it.copy(showInfoButton = show) }
            }
        }
        viewModelScope.launch {
            sessionRepository.swipeDownAction.collect { action ->
                _uiState.update { it.copy(swipeDownAction = action) }
            }
        }
        viewModelScope.launch {
            sessionRepository.fullscreenSwipeDownUsesAction.collect { usesAction ->
                _uiState.update { it.copy(fullscreenSwipeDownUsesAction = usesAction) }
            }
        }
    }

    fun completeSwipeTutorial() {
        viewModelScope.launch {
            sessionRepository.setHasCompletedSwipeTutorial(true)
        }
    }

    private fun applySettings(settings: SwipeSettings) {
        val order = settings.behavior.sortOrder
        val category = when (order) {
            SortOrder.CHRONOLOGICAL_DESC, SortOrder.CHRONOLOGICAL_ASC, SortOrder.SHUFFLED -> SortCategory.TIME
            SortOrder.SIZE_DESC, SortOrder.SIZE_ASC -> SortCategory.SIZE
            else -> SortCategory.TYPE
        }
        val oldOrder = _uiState.value.sortOrder
        val pos = settings.positions
        val vis = settings.visibility
        val behavior = settings.behavior
        _uiState.update { it.copy(
            playbackBehavior = behavior.playback,
            fullscreenButtonPosition = pos.fullscreen,
            immichButtonPosition = pos.immich,
            rotationButtonPosition = pos.rotation,
            muteButtonPosition = pos.mute,
            showFullscreenButton = vis.fullscreen,
            showImmichButton = vis.immich,
            showRotationButton = vis.rotation,
            showMuteButton = vis.mute,
            showDownloadButton = vis.download,
            downloadButtonPosition = pos.download,
            showShareButton = vis.share,
            shareButtonPosition = pos.share,
            showFullSizeButton = vis.fullSize,
            fullSizeButtonPosition = pos.fullSize,
            showPeopleButton = vis.people,
            peopleButtonPosition = pos.people,
            showSwipeButtons = vis.swipeButtons,
            autoNextOnFav = behavior.autoNextOnFavorite,
            showArchiveButton = vis.archive,
            syncLocalDeletion = behavior.syncLocalDeletion,
            trashLocalDeletion = behavior.trashLocalDeletion,
            sortOrder = order,
            sortCategory = category,
            tapToSwipeEnabled = behavior.tapToSwipe,
            keepFullResolution = behavior.keepFullResolution,
            showFavoriteButton = vis.favorite,
            showLockButton = vis.lock
        )}
        if (oldOrder != order) {
            pendingJumpToFirstUnprocessed = true
        }
    }

    private fun loadAssetsAndDecisions() {
        assetsJob?.cancel()
        assetsJob = viewModelScope.launch {
            try {
                val config = sessionRepository.sessionConfig.first() ?: return@launch
                
                if (allAssetsFoundFlow.value.isEmpty()) {
                    _uiState.update { it.copy(isLoading = true, isFetchingAssets = true) }
                }
                isAssetsLoadingFlow.value = true
                isFetchingAssetsFlow.value = true

                launch { fetchAssetsLoop(config.userId) }
                launch { observeFavorites(config.userId) }
                observeDecisionsAndAssets(config.userId)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                AppLogger.e("Swipe", "Error loading album", e)
                _uiState.update { it.copy(isLoading = false, isFetchingAssets = false, error = e.message) }
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun fetchAssetsLoop(userId: String) {
        try {
            // These settings come from DataStore, which emits again after ANY write (a recent album, say), even
            // when the value is the same. Without this, such a write reloaded the photos and jumped the deck back
            // to the first unprocessed one.
            combine(
                sessionRepository.sortOrder, sessionRepository.includeArchived, otherOwners.names(userId), ::Triple
            ).distinctUntilChanged().flatMapLatest { (sortOrder, includeArchived, otherOwnerNames) ->
                pendingJumpToFirstUnprocessed = true
                isAssetsLoadingFlow.value = true
                isFetchingAssetsFlow.value = true
                _uiState.update { it.copy(includeArchived = includeArchived, otherOwnerNames = otherOwnerNames) }
                assetRepository.getAssetsByAlbum(
                    albumId = _uiState.value.albumId,
                    includeArchived = includeArchived,
                    userId = userId,
                    sortOrder = sortOrder,
                    shuffleSeed = sessionManager.globalShuffleSeed
                )
            }.buffer(Channel.RENDEZVOUS).collect { batch ->
                if (batch.isProgressOnly) {
                    _uiState.update { it.copy(syncLoadedCount = batch.loadedCount, syncTotalCount = batch.total) }
                    return@collect
                }
                if (batch.foreignAssetIds.isNotEmpty()) dropPendingDecisions(batch.foreignAssetIds, userId)
                recordNothingToSort(batch, userId)
                _uiState.update { it.copy(
                    remoteTotalCount = if (!batch.isLocalCache || batch.total > it.remoteTotalCount) batch.total else it.remoteTotalCount,
                    syncLoadedCount = batch.assets.size,
                    syncTotalCount = batch.total,
                    isFetchingAssets = batch.isSyncing
                )}
                
                allAssetsFoundFlow.value = batch.assets
                
                if (!batch.isLocalCache || !batch.isSyncing) {
                    isAssetsLoadingFlow.value = false
                }
                isFetchingAssetsFlow.value = batch.isSyncing

                if (batch.assets.isNotEmpty()) _uiState.first { it.hasCompletedSwipeTutorial }
            }
        } finally {
            isAssetsLoadingFlow.value = false
            isFetchingAssetsFlow.value = false
        }
    }

    // A decision saved on another user's photo before it was skipped could never sync and would stay pending forever.
    private suspend fun dropPendingDecisions(assetIds: Set<String>, userId: String) {
        try {
            val pending = swipeDecisionRepository.getUnsyncedAssetIds(userId).toHashSet()
            val stuck = assetIds.filter { it in pending }
            if (stuck.isNotEmpty()) swipeDecisionRepository.removeDecisions(stuck, userId)
            val stuckFavorites = swipeDecisionRepository.getPendingFavorites(userId).first().keys.filter { it in assetIds }
            if (stuckFavorites.isNotEmpty()) swipeDecisionRepository.removePendingFavorites(stuckFavorites, userId)
        } catch (e: Exception) {
            e.rethrowIfCancelled()
            AppLogger.w("SwipeViewModel", "Could not drop pending decisions on skipped photos: ${e.message}")
        }
    }

    // Home lists an album with none of your photos as having nothing to sort. Only a finished load from the
    // server can say so; a cache batch or a failed fetch leaves the last answer alone.
    private suspend fun recordNothingToSort(batch: AssetBatch, userId: String) {
        val album = currentAlbum ?: return
        if (album.isVirtual || batch.isSyncing) return
        val nothingToSort = when {
            batch.assets.isEmpty() && batch.foreignAssetIds.isNotEmpty() -> true
            batch.assets.isNotEmpty() && !batch.isLocalCache -> false
            else -> return
        }
        try {
            sessionRepository.setNothingToSort(userId, album.id, nothingToSort)
        } catch (e: Exception) {
            e.rethrowIfCancelled()
            AppLogger.w("SwipeViewModel", "Could not record whether ${album.id} has anything to sort: ${e.message}")
        }
    }

    /** Keeps this album's unsent favorites in step with the saved ones, which "Sync all" on the home screen also sends. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun observeFavorites(userId: String) {
        val savedFavorites = favoriteChangesRunning.flatMapLatest { running ->
            flow {
                emit(null)
                // Read again after every change, so an answer from before it can't bring the old value back.
                if (running == 0) emitAll(swipeDecisionRepository.getPendingFavorites(userId))
            }
        }
        combine(savedFavorites, allAssetsFoundFlow, ::Pair).collect { (saved, assets) ->
            if (saved == null || favoriteChangesRunning.value > 0) return@collect
            val pending = if (saved.isEmpty()) saved else {
                val albumIds = assets.mapTo(HashSet()) { it.id }
                saved.filterKeys { it in albumIds }
            }
            val state = _uiState.value
            if (pending == state.localFavorites) return@collect
            _uiState.update { it.copy(localFavorites = pending) }
            // Sent from the home screen: the photo itself still has the old value. The others are read when they come up.
            val current = state.currentAsset?.id ?: return@collect
            if (current in state.localFavorites && current !in pending) loadAssetDetail(current, state.currentIndex)
        }
    }

    private fun setLocalFavorite(assetId: String, isFavorite: Boolean?) {
        _uiState.update {
            it.copy(
                localFavorites = if (isFavorite == null) it.localFavorites - assetId
                else it.localFavorites + (assetId to isFavorite)
            )
        }
        val written = queueDecisionWrite { userId ->
            if (isFavorite == null) swipeDecisionRepository.removePendingFavorites(listOf(assetId), userId)
            else swipeDecisionRepository.savePendingFavorite(assetId, userId, isFavorite)
        } ?: return
        favoriteChangesRunning.update { it + 1 }
        written.invokeOnCompletion { favoriteChangesRunning.update { it - 1 } }
    }

    private suspend fun observeDecisionsAndAssets(userId: String) {
        combine(
            swipeDecisionRepository.getDecisionsForAlbum(_uiState.value.albumId, userId),
            allAssetsFoundFlow,
            isAssetsLoadingFlow,
            isFetchingAssetsFlow
        ) { localDecisions, allAssetsFound, isInitialLoading, isFetching ->
            val validAssetIds = allAssetsFound.map { it.id }.toSet()
            val decisionMap = localDecisions
                .filter { it.assetId in validAssetIds }
                .associate { entity ->
                    val d = try { SwipeDecision.valueOf(entity.decision) } catch (_: Exception) { SwipeDecision.KEEP }
                    entity.assetId to d
                }
            val sizeMap = localDecisions.associate { it.assetId to (it.fileSize ?: 0L) }
            
            val dbDecisionIds = localDecisions.mapTo(HashSet()) { it.assetId }
            val removedExternally = knownDbDecisionIds - dbDecisionIds
            knownDbDecisionIds = dbDecisionIds

            fun isStillValid(assetId: String) = isFetching || assetId in validAssetIds
            val liveDecisions = _uiState.value.decisions.filterKeys { isStillValid(it) }
            val currentDecisions = liveDecisions.filterKeys { it !in removedExternally }
            val currentSizes = _uiState.value.assetSizes
            val mergedDecisions = decisionMap + currentDecisions
            val mergedSizes = sizeMap + currentSizes

            val derivedHistory = if (_uiState.value.history.isEmpty()) {
                localDecisions.filter { !it.isSynced && it.assetId in validAssetIds }.map { it.assetId }
            } else _uiState.value.history.filter { isStillValid(it) && it !in removedExternally }

            val existingDetailsMap = masterWorkPile.associateBy { it.id }
            masterWorkPile = allAssetsFound.map { asset -> existingDetailsMap[asset.id] ?: asset }
            
            val isResetting = localDecisions.isEmpty() && liveDecisions.isNotEmpty()
            val shouldJump = pendingJumpToFirstUnprocessed || _uiState.value.assets.isEmpty() || isResetting
            if (shouldJump && !isInitialLoading) {
                pendingJumpToFirstUnprocessed = false
            }
            
            refreshSortedWorkPile(
                jumpToFirstUnprocessed = shouldJump,
                overrideDecisions = mergedDecisions,
                overrideSizes = mergedSizes,
                overrideHistory = derivedHistory,
                overrideIsLoading = isInitialLoading,
                overrideIsFetchingAssets = isFetching || isInitialLoading
            )
        }.collect {}
    }

    private fun SwipeDecision?.isFinalProcessed(): Boolean = this != null

    // The last sort. A refresh that changes neither the assets nor the order (every swipe causes one) reuses
    // it instead of sorting the whole album again.
    private var lastSortInput: List<Asset>? = null
    private var lastSortOrder: SortOrder? = null
    private var lastSorted: List<Asset> = emptyList()

    private fun refreshSortedWorkPile(
        jumpToFirstUnprocessed: Boolean = false,
        overrideDecisions: Map<String, SwipeDecision>? = null,
        overrideSizes: Map<String, Long>? = null,
        overrideHistory: List<String>? = null,
        overrideIsLoading: Boolean? = null,
        overrideIsFetchingAssets: Boolean? = null
    ) {
        val decisions = overrideDecisions ?: _uiState.value.decisions
        val assetSizes = overrideSizes ?: _uiState.value.assetSizes
        val history = overrideHistory ?: _uiState.value.history
        val order = _uiState.value.sortOrder
        val before = _uiState.value

        sortingJob?.cancel()
        sortingJob = viewModelScope.launch {
            val pile = masterWorkPile
            val sorted = if (lastSortOrder == order && lastSortInput == pile) {
                lastSorted
            } else {
                kotlinx.coroutines.withContext(sortDispatcher) {
                    assetRepository.applySort(pile, order, sessionManager.globalShuffleSeed)
                }.also {
                    lastSortInput = pile
                    lastSortOrder = order
                    lastSorted = it
                }
            }

            _uiState.update { state ->
                // Swipes and undos made while the sort ran come on top of what it started from.
                val decisions = decisions.withChanges(from = before.decisions, to = state.decisions)
                val history = if (state.history == before.history) history else state.history
                val currentAssetId = state.assets.getOrNull(state.currentIndex)?.id
                val shouldForceJump = jumpToFirstUnprocessed || pendingJumpToFirstUnprocessed || state.sortOrder != order
                
                var nextIndex = if (shouldForceJump) {
                    sorted.indexOfFirst { !decisions[it.id].isFinalProcessed() }
                } else {
                    val indexInNewList = if (currentAssetId != null) sorted.indexOfFirst { it.id == currentAssetId } else -1
                    
                    val decisionUnchanged = currentAssetId != null && decisions[currentAssetId] == state.decisions[currentAssetId]
                    if (indexInNewList != -1 && (!decisions[currentAssetId].isFinalProcessed() || decisionUnchanged)) {
                        indexInNewList
                    } else {
                        sorted.indexOfFirst { !decisions[it.id].isFinalProcessed() }
                    }
                }

                if (nextIndex == -1) nextIndex = sorted.size

                state.copy(
                    assets = sorted,
                    masterWorkPile = masterWorkPile,
                    sortOrder = order,
                    currentIndex = nextIndex,
                    decisions = decisions,
                    assetSizes = assetSizes,
                    history = history,
                    isLoading = overrideIsLoading ?: state.isLoading,
                    isFetchingAssets = overrideIsFetchingAssets ?: state.isFetchingAssets
                )
            }
            
            val state = _uiState.value
            if (state.currentIndex < state.assets.size) {
                loadAssetDetail(state.assets[state.currentIndex].id, state.currentIndex)
            }
        }
    }

    /** These decisions with what was added, changed or removed between [from] and [to]. */
    private fun Map<String, SwipeDecision>.withChanges(
        from: Map<String, SwipeDecision>,
        to: Map<String, SwipeDecision>
    ): Map<String, SwipeDecision> =
        if (from == to) this else this - (from.keys - to.keys) + to.filter { (id, decision) -> from[id] != decision }

    private fun loadAssetDetail(assetId: String, index: Int) {
        viewModelScope.launch {
            try {
                val detail = assetRepository.getAssetDetail(assetId)
                
                val currentAssets = _uiState.value.assets
                val existingAsset = currentAssets.getOrNull(index)?.takeIf { it.id == assetId }
                if (existingAsset != null && existingAsset == detail) {
                    return@launch
                }

                val masterIndex = masterWorkPile.indexOfFirst { it.id == assetId }
                if (masterIndex != -1) {
                    val newMaster = masterWorkPile.toMutableList()
                    newMaster[masterIndex] = detail
                    masterWorkPile = newMaster
                }

                val updatedAssets = currentAssets.toMutableList()
                if (index < updatedAssets.size && updatedAssets[index].id == assetId) {
                    updatedAssets[index] = detail
                }
                val newSizes = _uiState.value.assetSizes.toMutableMap()
                detail.exifInfo?.fileSizeInBytes?.let { newSizes[assetId] = it }
                _uiState.update { it.copy(assets = updatedAssets, masterWorkPile = masterWorkPile, assetSizes = newSizes) }
            } catch (_: Exception) {}
        }
    }

    // Assets a favorite swipe favorited, with the local favorite flag they had before it (null: none), so undoing the swipe can put it back.
    private val swipeFavorites = mutableMapOf<String, Boolean?>()

    private fun undoSwipeFavorite(assetId: String) {
        if (assetId !in swipeFavorites) return
        setLocalFavorite(assetId, swipeFavorites.remove(assetId))
    }

    /** True when going from [before] to [after] sorts the last undecided photo; re-swiping a sorted album doesn't. */
    private fun finishesAlbum(
        assets: List<Asset>,
        before: Map<String, SwipeDecision>,
        after: Map<String, SwipeDecision>
    ) = assets.all { it.id in after } && assets.any { it.id !in before }

    /** The finished screen has started its animation, so coming back to it shows the end state. */
    fun onFinishedAlbumShown() { _uiState.update { it.copy(hasJustFinishedAlbum = false) } }

    fun onSwipe(decision: SwipeDecision) {
        pendingJumpToFirstUnprocessed = false
        val currentState = _uiState.value
        val currentAsset = currentState.currentAsset ?: return
        
        AppLogger.d("SwipeViewModel", "Swiped asset ${currentAsset.id}: $decision")
        swipeFavorites.remove(currentAsset.id)

        val newDecisions = currentState.decisions.toMutableMap()
        newDecisions[currentAsset.id] = decision
        val newHistory = currentState.history.toMutableList()
        newHistory.add(currentAsset.id)
        
        val nextIndex = currentState.assets.indices.firstOrNull { i ->
            i > currentState.currentIndex && !newDecisions[currentState.assets[i].id].isFinalProcessed()
        } ?: currentState.assets.size

        _uiState.update { it.copy(
            currentIndex = nextIndex,
            decisions = newDecisions,
            history = newHistory,
            hasJustFinishedAlbum = nextIndex == currentState.assets.size &&
                finishesAlbum(currentState.assets, currentState.decisions, newDecisions),
            isFullResolution = it.staysFullResolution
        )}

        val albumId = _uiState.value.albumId
        queueDecisionWrite { userId ->
            swipeDecisionRepository.saveDecision(currentAsset.id, albumId, userId, decision.name, currentAsset.exifInfo?.fileSizeInBytes)
        }

        if (nextIndex < currentState.assets.size) {
            loadAssetDetail(currentState.assets[nextIndex].id, nextIndex)
        }
    }

    /**
     * [assetId] is the photo that was swiped, for a card that flies off before its swipe counts. If an undo or a jump has
     * made another photo the current one by then, the swipe is dropped rather than landing on that photo.
     */
    fun performSwipeAction(action: SwipeAction, assetId: String? = null) {
        if (assetId != null && assetId != _uiState.value.currentAsset?.id) return
        when (action) {
            SwipeAction.KEEP -> onSwipe(SwipeDecision.KEEP)
            SwipeAction.DELETE -> onSwipe(SwipeDecision.DELETE)
            SwipeAction.ARCHIVE -> onSwipe(SwipeDecision.ARCHIVE)
            SwipeAction.LOCK -> onSwipe(SwipeDecision.LOCK)
            SwipeAction.UNDO -> undo()
            // The details panel lives in the card, which opens it itself.
            SwipeAction.DETAILS -> Unit
            SwipeAction.ALBUM -> openAddToAlbumDialog()
            SwipeAction.RATING -> _uiState.update { it.copy(showRatingDialog = true) }
            SwipeAction.FAVORITE -> {
                val state = _uiState.value
                val asset = state.currentAsset ?: return
                // Sets rather than toggles, so swiping an asset that is already a favorite doesn't un-favorite it.
                val newlyFavorited = !state.isFavorite(asset.id)
                if (newlyFavorited) setLocalFavorite(asset.id, true)
                onSwipe(SwipeDecision.KEEP)
                if (newlyFavorited) swipeFavorites[asset.id] = state.localFavorites[asset.id]
            }
        }
    }

    fun undo() {
        val currentState = _uiState.value
        val lastAssetId = currentState.history.lastOrNull() ?: return
        
        val newHistory = currentState.history.toMutableList()
        newHistory.removeAt(newHistory.size - 1)
        val newDecisions = currentState.decisions.toMutableMap()
        newDecisions.remove(lastAssetId)
        
        val prevIndex = currentState.assets.indexOfFirst { it.id == lastAssetId }
        
        _uiState.update { it.copy(
            currentIndex = if (prevIndex != -1) prevIndex else it.currentIndex,
            history = newHistory,
            decisions = newDecisions,
            hasJustFinishedAlbum = false,
            isFullResolution = it.staysFullResolution
        )}
        undoSwipeFavorite(lastAssetId)

        queueDecisionWrite { userId -> swipeDecisionRepository.removeDecision(lastAssetId, userId) }
    }

    fun undoSpecificDecision(assetId: String) {
        // Nobody signed in: nothing to undo.
        queueDecisionWrite { userId -> swipeDecisionRepository.removeDecision(assetId, userId) } ?: return

        _uiState.update { state ->
            val newHistory = state.history.toMutableList()
            newHistory.remove(assetId)
            val newDecisions = state.decisions.toMutableMap()
            newDecisions.remove(assetId)
            state.copy(
                history = newHistory,
                decisions = newDecisions
            )
        }
        undoSwipeFavorite(assetId)
    }

    fun setSortOrder(order: SortOrder) {
        if (_uiState.value.sortOrder != order) {
            pendingJumpToFirstUnprocessed = true
            _uiState.update { it.copy(isLoading = true, sortOrder = order) }
            viewModelScope.launch { sessionRepository.saveSortOrder(order) }
        } else {
            refreshSortedWorkPile(jumpToFirstUnprocessed = true)
        }
    }

    fun retryLoading() { loadAssetsAndDecisions() }
    fun toggleFavoriteFor(assetId: String) {
        val state = _uiState.value
        val newFav = !state.isFavorite(assetId)
        // Back to what the server has: nothing left to send. During a sync the server may just have been told otherwise.
        val isServerValue = !state.isSyncing && state.assets.find { it.id == assetId }?.isFavorite == newFav
        setLocalFavorite(assetId, if (isServerValue) null else newFav)

        if (newFav && _uiState.value.autoNextOnFav && assetId == _uiState.value.currentAsset?.id) {
            onSwipe(SwipeDecision.KEEP)
        }
    }

    fun toggleFavorite() {
        val asset = _uiState.value.currentAsset ?: return
        toggleFavoriteFor(asset.id)
    }
    fun toggleSummary(visible: Boolean) { _uiState.update { it.copy(showSummary = visible) } }
    fun onSummaryAnimationFinished() { _uiState.update { it.copy(isSummaryAnimating = false) } }
    fun toggleTimeline() { viewModelScope.launch { sessionRepository.saveShowTimeline(!_uiState.value.showTimeline) } }
    fun toggleFullscreen(visible: Boolean) { _uiState.update { it.copy(isFullscreenMode = visible) } }
    fun toggleResetConfirmation(visible: Boolean) { _uiState.update { it.copy(showResetConfirmation = visible) } }
    fun toggleFullResolution() {
        _uiState.update { it.copy(isFullResolution = !it.isFullResolution && !it.isFullResolutionLocked, isFullResolutionLocked = false) }
    }

    /** Keeps full resolution on across swipes, or turns it off when it already stays on. */
    fun toggleFullResolutionLock() {
        _uiState.update {
            val lock = !it.staysFullResolution
            it.copy(isFullResolution = lock, isFullResolutionLocked = lock)
        }
    }

    /** Falls back to the preview of the current photo. A lock holds, so the next one tries its original again. */
    fun onFullResolutionFailed() { _uiState.update { it.copy(isFullResolution = false) } }
    fun toggleMute() { _uiState.update { it.copy(isMuted = !_uiState.value.isMuted) } }

    suspend fun loadAlbumNames(assetId: String): List<String> = try {
        albumRepository.getAlbumsForAsset(assetId).filter { !it.isVirtual }.map { it.albumName }
    } catch (e: Exception) {
        e.rethrowIfCancelled()
        AppLogger.e("SwipeViewModel", "Error loading albums for asset", e)
        emptyList()
    }

    /** Saves the description on the server, then mirrors it into the deck. False when the request failed. */
    suspend fun saveDescription(assetId: String, description: String): Boolean = try {
        val asset = _uiState.value.assets.find { it.id == assetId } ?: masterWorkPile.find { it.id == assetId }
        assetRepository.updateAssetDescription(assetId, description, asset?.let(::otherOwnerId))
        fun Asset.withDescription() =
            copy(exifInfo = (exifInfo ?: ExifInfo()).copy(description = description))
        val masterIndex = masterWorkPile.indexOfFirst { it.id == assetId }
        if (masterIndex != -1) {
            masterWorkPile = masterWorkPile.toMutableList().also { it[masterIndex] = it[masterIndex].withDescription() }
        }
        _uiState.update { state ->
            val index = state.assets.indexOfFirst { it.id == assetId }
            if (index == -1) state.copy(masterWorkPile = masterWorkPile)
            else state.copy(
                assets = state.assets.toMutableList().also { it[index] = it[index].withDescription() },
                masterWorkPile = masterWorkPile
            )
        }
        true
    } catch (e: Exception) {
        e.rethrowIfCancelled()
        false
    }

    // Bumped each time the add to album dialog opens or closes. A request started in the dialog only updates the
    // dialog's state if this still matches when the request finishes, so a late reply can't tick an album for a
    // photo the dialog was reopened on, or close a dialog opened after it.
    private var albumDialogSession = 0

    private fun isAlbumDialogSession(session: Int) =
        session == albumDialogSession && _uiState.value.showAddToAlbumDialog

    fun openAddToAlbumDialog() {
        albumDialogSession++
        _uiState.update { it.copy(showAddToAlbumDialog = true, albumDialogAsset = it.currentAsset) }
        loadAlbumsForAddToAlbum()
        loadAlbumMembership()
    }

    /** Finds which albums already hold the dialog's photo, so the dialog can tick them. */
    private fun loadAlbumMembership() {
        val asset = _uiState.value.albumDialogAsset ?: return
        val session = albumDialogSession
        _uiState.update { it.copy(albumIdsContainingAsset = emptySet(), isLoadingAlbumMembership = true) }
        viewModelScope.launch {
            val albumIds = runCatchingCancellable { albumRepository.getAlbumsForAsset(asset.id) }
                .onFailure { AppLogger.e("SwipeViewModel", "Error loading the albums of the asset", it) }
                .getOrNull()
                ?.filter { !it.isVirtual }
                ?.map { it.id }
                ?.toSet()
                .orEmpty()
            if (!isAlbumDialogSession(session)) return@launch
            _uiState.update { it.copy(albumIdsContainingAsset = albumIds, isLoadingAlbumMembership = false) }
        }
    }

    fun loadAlbumsForAddToAlbum() {
        _uiState.update { it.copy(isFetchingAlbumsForDialog = true) }
        viewModelScope.launch {
            try {
                val userId = sessionRepository.sessionConfig.first()?.userId.orEmpty()
                // Albums shared with you as a viewer would reject the add.
                val albums = albumRepository.getAlbumsRaw().filter { !it.isVirtual && it.canAddAssets(userId) }
                val recentRank = sessionRepository.recentAlbumIds.first().withIndex().associate { it.value to it.index }
                // Stable sort: albums never used keep the server's order below the recent ones.
                val sorted = albums.sortedBy { recentRank[it.id] ?: Int.MAX_VALUE }
                _uiState.update { it.copy(albumsForAddToAlbum = sorted, isFetchingAlbumsForDialog = false) }
            } catch (e: Exception) {
                e.rethrowIfCancelled()
                AppLogger.e("SwipeViewModel", "Error loading albums for dialog", e)
                _uiState.update { it.copy(isFetchingAlbumsForDialog = false) }
            }
        }
    }

    fun dismissAddToAlbumDialog() {
        albumDialogSession++
        _uiState.update {
            it.copy(
                showAddToAlbumDialog = false,
                albumDialogAsset = null,
                albumIdsContainingAsset = emptySet(),
                isLoadingAlbumMembership = false,
                albumIdsInFlight = emptySet()
            )
        }
    }

    fun dismissRatingDialog() {
        _uiState.update { it.copy(showRatingDialog = false) }
    }

    fun openPeopleDialog() {
        _uiState.update { it.copy(showPeopleDialog = true) }
    }

    fun dismissPeopleDialog() {
        _uiState.update { it.copy(showPeopleDialog = false) }
    }

    /** The owner of a photo of another account, or null for the user's own. */
    private fun otherOwnerId(asset: Asset): String? = asset.ownerId.takeIf { it in _uiState.value.otherOwnerNames }

    /**
     * Whether the user may add [asset] to albums, telling the screen if not. Immich doesn't let anyone but the owner, and
     * answers such a request as if it had worked.
     */
    private fun checkCanAddToAlbum(asset: Asset): Boolean {
        val isAllowed = otherOwnerId(asset) == null
        if (!isAllowed) _albumAddRefusedChannel.trySend(Unit)
        return isAllowed
    }

    // onResult gets the permission the API key lacks when the server refused the request for that.
    fun rateCurrentAsset(rating: Int, onResult: (Boolean, Int, String?) -> Unit) {
        val asset = _uiState.value.currentAsset ?: return
        viewModelScope.launch {
            try {
                assetRepository.updateAssets(listOf(asset.id), rating = rating, ownerId = otherOwnerId(asset))
                mirrorRating(asset.id, rating)
                onResult(true, rating, null)
            } catch (e: Exception) {
                e.rethrowIfCancelled()
                onResult(false, rating, e.missingPermission())
            }
        }
    }

    // onResult gets the permission the API key lacks when the server refused the request for that.
    // False when the photo can't be added to albums, in which case onResult isn't called.
    fun addCurrentAssetToAlbum(targetAlbum: Album, onResult: (Boolean, String, String?) -> Unit): Boolean {
        val asset = _uiState.value.currentAsset ?: return false
        if (!checkCanAddToAlbum(asset)) return false
        viewModelScope.launch {
            try {
                val result = albumRepository.addAssetToAlbum(targetAlbum.id, asset.id)
                if (result.isSuccess) onAssetAddedToAlbum(asset, targetAlbum.id)
                onResult(result.isSuccess, targetAlbum.albumName, result.exceptionOrNull().missingPermission())
            } catch (e: Exception) {
                e.rethrowIfCancelled()
                AppLogger.e("SwipeViewModel", "Error adding asset to album ${targetAlbum.albumName}", e)
                onResult(false, targetAlbum.albumName, null)
            }
        }
        return true
    }

    /**
     * Adds the dialog's photo to the album, or removes it when the album already holds it. The dialog stays
     * open, so several albums can be changed in a row. It always acts on the photo the dialog was opened for,
     * not on whatever the deck shows now. [onResult] gets whether it worked, the album's name, whether the
     * change was a removal, and the permission the API key lacks when the server refused for that.
     */
    fun toggleAssetInAlbum(targetAlbum: Album, onResult: (Boolean, String, Boolean, String?) -> Unit) {
        val asset = _uiState.value.albumDialogAsset ?: return
        val state = _uiState.value
        if (state.isLoadingAlbumMembership || targetAlbum.id in state.albumIdsInFlight) return
        val removing = targetAlbum.id in state.albumIdsContainingAsset
        if (!removing && !checkCanAddToAlbum(asset)) return
        val session = albumDialogSession
        _uiState.update { it.copy(albumIdsInFlight = it.albumIdsInFlight + targetAlbum.id) }
        viewModelScope.launch {
            val result = try {
                if (removing) {
                    albumRepository.removeAssetsFromAlbum(targetAlbum.id, listOf(asset.id))
                } else {
                    albumRepository.addAssetToAlbum(targetAlbum.id, asset.id)
                }
            } catch (e: Exception) {
                e.rethrowIfCancelled()
                Result.failure(e)
            }
            val succeeded = result.isSuccess
            if (succeeded) {
                // The server has made the change by now, so a failing local write must not undo the tick or crash.
                try {
                    if (removing) onAssetRemovedFromAlbum(asset, targetAlbum.id) else onAssetAddedToAlbum(asset, targetAlbum.id)
                } catch (e: Exception) {
                    e.rethrowIfCancelled()
                    AppLogger.e("SwipeViewModel", "Error saving the album change of the asset locally", e)
                }
            }
            // A late reply for a dialog that has since closed or reopened must not touch the new dialog's state.
            if (isAlbumDialogSession(session)) {
                _uiState.update { it.afterAlbumToggle(targetAlbum.id, removing, succeeded) }
                // In Orphans the asset leaves the deck once it is in an album, so the dialog has nothing left to show.
                if (succeeded && !removing && _uiState.value.albumId == Album.VIRTUAL_ORPHANS_ID) dismissAddToAlbumDialog()
            }
            onResult(succeeded, targetAlbum.albumName, removing, result.exceptionOrNull().missingPermission())
        }
    }

    private fun SwipeUiState.afterAlbumToggle(albumId: String, removed: Boolean, succeeded: Boolean): SwipeUiState {
        val inFlight = albumIdsInFlight - albumId
        if (!succeeded) return copy(albumIdsInFlight = inFlight)
        val delta = if (removed) -1 else 1
        return copy(
            albumIdsInFlight = inFlight,
            albumIdsContainingAsset = if (removed) albumIdsContainingAsset - albumId else albumIdsContainingAsset + albumId,
            // The count follows along; the list keeps its order so tiles don't jump while several are changed.
            albumsForAddToAlbum = albumsForAddToAlbum.map {
                if (it.id == albumId) it.copy(assetCount = (it.assetCount + delta).coerceAtLeast(0)) else it
            }
        )
    }

    /** Puts the new rating into the deck's copy of the asset, so the details panel shows it without a reload. */
    private fun mirrorRating(assetId: String, rating: Int) {
        fun Asset.withRating() = copy(exifInfo = (exifInfo ?: ExifInfo()).copy(rating = rating))
        val masterIndex = masterWorkPile.indexOfFirst { it.id == assetId }
        if (masterIndex != -1) {
            masterWorkPile = masterWorkPile.toMutableList().also { it[masterIndex] = it[masterIndex].withRating() }
        }
        _uiState.update { state ->
            val index = state.assets.indexOfFirst { it.id == assetId }
            if (index == -1) state.copy(masterWorkPile = masterWorkPile)
            else state.copy(
                assets = state.assets.toMutableList().also { it[index] = it[index].withRating() },
                masterWorkPile = masterWorkPile
            )
        }
    }

    fun createAlbumWithCurrentAsset(albumName: String, onResult: (Boolean, String, String?) -> Unit) {
        val asset = _uiState.value.albumDialogAsset ?: _uiState.value.currentAsset ?: return
        if (!checkCanAddToAlbum(asset)) return
        val session = albumDialogSession
        viewModelScope.launch {
            try {
                val created = albumRepository.createAlbum(albumName, listOf(asset.id))
                created.getOrNull()?.let { album ->
                    onAssetAddedToAlbum(asset, album.id)
                    // In Orphans the photo has left the deck, so there is nothing more to change; elsewhere the
                    // dialog stays open with the new album at the top, ticked.
                    if (isAlbumDialogSession(session)) {
                        if (_uiState.value.albumId == Album.VIRTUAL_ORPHANS_ID) dismissAddToAlbumDialog()
                        else showCreatedAlbumInDialog(album)
                    }
                }
                onResult(created.isSuccess, albumName, created.exceptionOrNull().missingPermission())
            } catch (e: Exception) {
                e.rethrowIfCancelled()
                AppLogger.e("SwipeViewModel", "Error creating album $albumName", e)
                onResult(false, albumName, null)
            }
        }
    }

    private fun showCreatedAlbumInDialog(album: Album) {
        _uiState.update { state ->
            if (!state.showAddToAlbumDialog) return@update state
            state.copy(
                albumIdsContainingAsset = state.albumIdsContainingAsset + album.id,
                albumsForAddToAlbum = listOf(album.copy(assetCount = maxOf(album.assetCount, 1))) +
                    state.albumsForAddToAlbum.filter { it.id != album.id }
            )
        }
    }

    private suspend fun onAssetRemovedFromAlbum(asset: Asset, albumId: String) {
        val config = sessionRepository.sessionConfig.first()
        if (config != null) {
            assetRepository.deleteAlbumAssets(albumId, config.userId, listOf(asset.id))
        }
    }

    private suspend fun onAssetAddedToAlbum(asset: Asset, albumId: String) {
        sessionRepository.addRecentAlbumId(albumId)
        val config = sessionRepository.sessionConfig.first()
        if (config != null) {
            assetRepository.deleteAlbumAssets(Album.VIRTUAL_ORPHANS_ID, config.userId, listOf(asset.id))
        }
        if (_uiState.value.albumId == Album.VIRTUAL_ORPHANS_ID) {
            allAssetsFoundFlow.value = allAssetsFoundFlow.value.filter { it.id != asset.id }
        }
        _uiState.update { it.copy(albumAddSuccessCount = it.albumAddSuccessCount + 1) }
    }
    fun rotateCurrentAsset() {
        val asset = _uiState.value.currentAsset ?: return
        val currentRot = _uiState.value.getRotation(asset.id)
        val nextRot = (currentRot + 90) % 360
        val newRotations = _uiState.value.localRotations.toMutableMap()
        newRotations[asset.id] = nextRot
        _uiState.update { it.copy(localRotations = newRotations) }

        queueDecisionWrite { userId -> assetRepository.updateAssetRotation(asset.id, userId, nextRot) }
    }

    fun toggleArchive() { onSwipe(SwipeDecision.ARCHIVE) }
    fun toggleLock() { onSwipe(SwipeDecision.LOCK) }
    fun enterBulkMode(isDelete: Boolean) { _uiState.update { it.copy(isBulkDeleteMode = isDelete, isBulkKeepMode = !isDelete, bulkSelection = emptySet()) } }
    fun exitBulkMode() { _uiState.update { it.copy(isBulkDeleteMode = false, isBulkKeepMode = false, bulkSelection = emptySet()) } }
    fun setBulkSelection(ids: Set<String>, last: Int? = null) { _uiState.update { it.copy(bulkSelection = ids, bulkLastIndex = last) } }
    // Android 10 asks for consent one file at a time: the files still to delete once the current dialog is accepted.
    private var pendingLocalDeletes: List<android.net.Uri> = emptyList()

    /** The system delete dialog closed; [confirmed] when the user accepted it. */
    fun onLocalDeleteResult(confirmed: Boolean) {
        _uiState.update { it.copy(localDeletePendingIntent = null) }
        val remaining = pendingLocalDeletes
        pendingLocalDeletes = emptyList()
        if (!confirmed || remaining.isEmpty()) return
        viewModelScope.launch {
            val request = localMediaRepository.requestDeletion(remaining, trash = _uiState.value.trashLocalDeletion)
                ?: return@launch
            pendingLocalDeletes = request.remaining
            _uiState.update { it.copy(localDeletePendingIntent = request.intent) }
        }
    }
    fun downloadAsset(asset: Asset) { _downloadRequestChannel.trySend(asset) }
    fun shareAsset(asset: Asset) { _shareRequestChannel.trySend(asset) }
    fun onMoveToAsset(index: Int) {
        if (index in _uiState.value.assets.indices) {
            _uiState.update {
                it.copy(
                    currentIndex = index,
                    isFullResolution = if (index == it.currentIndex) it.isFullResolution else it.staysFullResolution
                )
            }
            loadAssetDetail(_uiState.value.assets[index].id, index)
        }
    }
    fun getNextUnprocessedIndex(s: SwipeUiState = _uiState.value): Int {
        return s.assets.indices.firstOrNull { i -> i > s.currentIndex && !s.decisions[s.assets[i].id].isFinalProcessed() } ?: -1
    }

    fun resetAlbumDecisions() {
        viewModelScope.launch {
            try {
                val albumId = _uiState.value.albumId
                val currentIds = masterWorkPile.map { it.id }
                // Behind any swipes still being written, so none of them can bring a decision back.
                val written = queueDecisionWrite { userId ->
                    swipeDecisionRepository.deleteDecisionsForAlbum(albumId, userId)
                    if (currentIds.isNotEmpty()) swipeDecisionRepository.removeDecisions(currentIds, userId)
                } ?: return@launch
                written.await()
                swipeFavorites.clear()

                pendingJumpToFirstUnprocessed = true
                _uiState.update { it.copy(
                    showResetConfirmation = false, 
                    history = emptyList(), 
                    decisions = emptyMap(),
                    currentIndex = 0
                ) }
                
                refreshSortedWorkPile(jumpToFirstUnprocessed = true)
            } catch (e: Exception) {
                e.rethrowIfCancelled()
                AppLogger.e("SwipeViewModel", "Error resetting album decisions", e)
                _uiState.update { it.copy(showResetConfirmation = false) }
            }
        }
    }

    fun executeBulkAction() {
        val s = _uiState.value
        val selection = s.bulkSelection
        val isDelete = s.isBulkDeleteMode
        val lastIdx = s.bulkLastIndex ?: s.currentIndex
        if (selection.isEmpty()) { exitBulkMode(); return }

        val decision = if (isDelete) SwipeDecision.DELETE else SwipeDecision.KEEP

        val newDecisions = s.decisions.toMutableMap()
        val newHistory = s.history.toMutableList()
        selection.forEach { id ->
            newDecisions[id] = decision
            if (!newHistory.contains(id)) {
                newHistory.add(id)
            }
        }

        val targetIndex = (lastIdx + 1).coerceAtMost(s.assets.size)
        val nextUnprocessedIndex = s.assets.indices.firstOrNull { i ->
            i >= targetIndex && !newDecisions.containsKey(s.assets[i].id)
        } ?: s.assets.size

        _uiState.update { it.copy(
            isBulkDeleteMode = false,
            isBulkKeepMode = false,
            bulkSelection = emptySet(),
            bulkLastIndex = null,
            currentIndex = nextUnprocessedIndex,
            decisions = newDecisions,
            history = newHistory,
            hasJustFinishedAlbum = nextUnprocessedIndex == s.assets.size &&
                finishesAlbum(s.assets, s.decisions, newDecisions),
            isFullResolution = it.staysFullResolution
        ) }

        if (nextUnprocessedIndex < s.assets.size) {
            loadAssetDetail(s.assets[nextUnprocessedIndex].id, nextUnprocessedIndex)
        }

        val albumId = s.albumId
        val sizes = s.assets.filter { it.id in selection }.associate { it.id to it.exifInfo?.fileSizeInBytes }
        queueDecisionWrite { userId ->
            selection.forEach { id ->
                swipeDecisionRepository.saveDecision(id, albumId, userId, decision.name, sizes[id])
            }
        }
    }

    fun applyChanges() {
        if (_uiState.value.isSyncing) return
        _uiState.update { it.copy(isSyncing = true, isSummaryAnimating = it.showSummary && it.deletedCount > 0) }
        viewModelScope.launch {
            val config = sessionRepository.sessionConfig.first()
            if (config == null) {
                _uiState.update { it.copy(isSyncing = false, isSummaryAnimating = false) }
                return@launch
            }
            // The sync looks up in the database which decisions are pending, so the last swipes have to be in there.
            queueDecisionWrite {}?.await()
            // The sent favorites leave the database before the photos here have their new value.
            favoriteChangesRunning.update { it + 1 }
            val currentState = _uiState.value
            try {
                val result = applySwipeDecisionsUseCase(
                    userId = config.userId,
                    currentAssets = currentState.assets,
                    decisions = currentState.decisions,
                    localRotations = currentState.localRotations,
                    localFavorites = currentState.localFavorites,
                    deletedCount = currentState.deletedCount,
                    deletedSize = currentState.deletedSize,
                    lockedCount = currentState.lockedCount
                )

                // One that failed is still to be sent, so the server doesn't have it yet.
                val sentFavorites = currentState.localFavorites - result.failedFavoriteIds
                if (sentFavorites.isNotEmpty()) {
                    masterWorkPile = masterWorkPile.map { asset ->
                        val newFav = sentFavorites[asset.id]
                        if (newFav != null) asset.copy(isFavorite = newFav) else asset
                    }
                    val updatedWorkPile = allAssetsFoundFlow.value.map { asset ->
                        val newFav = sentFavorites[asset.id]
                        if (newFav != null) asset.copy(isFavorite = newFav) else asset
                    }
                    allAssetsFoundFlow.value = updatedWorkPile
                }

                // The server image now shows these rotations (or there was none left to send), so they are
                // no longer added on top. The assets' own rotation may still hold the pending one from the cache.
                val syncedRotations = result.syncedRotationIds
                if (syncedRotations.isNotEmpty()) {
                    fun List<Asset>.withoutRotation() =
                        map { if (it.id in syncedRotations && it.rotation != 0) it.copy(rotation = 0) else it }
                    masterWorkPile = masterWorkPile.withoutRotation()
                    allAssetsFoundFlow.value = allAssetsFoundFlow.value.withoutRotation()
                    _uiState.update { state ->
                        state.copy(
                            // Kept if the photo was turned again while the sync ran.
                            localRotations = state.localRotations.filterNot { (id, rot) ->
                                id in syncedRotations && rot == currentState.localRotations[id]
                            },
                            assets = state.assets.withoutRotation()
                        )
                    }
                    _imagesChangedChannel.trySend(syncedRotations)
                }

                val toRemoveFromWorkPile = (result.toDelete + result.toLock).toSet()

                if (toRemoveFromWorkPile.isNotEmpty()) {
                    masterWorkPile = masterWorkPile.filter { it.id !in toRemoveFromWorkPile }
                    val updatedWorkPile = allAssetsFoundFlow.value.filter { it.id !in toRemoveFromWorkPile }
                    allAssetsFoundFlow.value = updatedWorkPile
                    
                    _uiState.update { it.copy(remoteTotalCount = (it.remoteTotalCount - toRemoveFromWorkPile.size).coerceAtLeast(0)) }
                }

                var pendingDeleteIntent: android.app.PendingIntent? = null
                // Off on Android 9 and lower, even if the setting was turned on before this was enforced.
                if (currentState.syncLocalDeletion && localMediaRepository.isDeletionSupported &&
                    result.deletedAssets.isNotEmpty()
                ) {
                    try {
                        val localUris = localMediaRepository.findLocalMediaUris(result.deletedAssets)
                        if (localUris.isNotEmpty()) {
                            val request = localMediaRepository.requestDeletion(
                                uris = localUris,
                                trash = currentState.trashLocalDeletion
                            )
                            pendingDeleteIntent = request?.intent
                            pendingLocalDeletes = request?.remaining.orEmpty()
                        }
                    } catch (e: Exception) {
                        e.rethrowIfCancelled()
                        AppLogger.e("SwipeViewModel", "Error resolving local media for deletion: ${e.message}", e)
                    }
                }

                // The summary can be closed during a sync to go on sorting. What was changed since is still pending.
                _uiState.update { state ->
                    state.copy(
                        decisions = state.decisions.filterKeys { it !in toRemoveFromWorkPile },
                        history = state.history.filter {
                            it !in toRemoveFromWorkPile && state.decisions[it] != currentState.decisions[it]
                        },
                        localFavorites = state.localFavorites.filter { (id, isFavorite) ->
                            id in result.failedFavoriteIds || currentState.localFavorites[id] != isFavorite
                        }
                    )
                }
                swipeFavorites.keys.retainAll(_uiState.value.history.toSet())

                pendingJumpToFirstUnprocessed = true
                refreshSortedWorkPile(jumpToFirstUnprocessed = true)

                isFetchingAssetsFlow.first { !it }
                val deleteFailed = ApplySwipeDecisionsUseCase.SyncStep.DELETE in result.failedSteps
                // The sync itself is done here. A quick one only waits to close the summary, so its animation isn't
                // cut off; closing the summary by hand ends the wait.
                if (!deleteFailed) _uiState.first { !it.isSummaryAnimating || !it.showSummary }
                _uiState.update { it.copy(
                    isSyncing = false,
                    isSummaryAnimating = false,
                    // Stays open when the photos could not be deleted, so they come back and can be tried again.
                    showSummary = it.showSummary && deleteFailed,
                    showSuccessAnimation = !result.hasFailures,
                    localDeletePendingIntent = pendingDeleteIntent
                ) }
                if (result.hasFailures) {
                    _syncIssueChannel.trySend(if (result.permissionDenied) SyncIssue.PERMISSION_DENIED else SyncIssue.FAILED)
                }

                if (!result.hasFailures) {
                    delay(2000.milliseconds)
                    _uiState.update { it.copy(showSuccessAnimation = false) }
                }
            } catch (e: Exception) {
                e.rethrowIfCancelled()
                AppLogger.e("SwipeViewModel", "Error applying changes: ${e.message}", e)
                _uiState.update { it.copy(isSyncing = false, isSummaryAnimating = false, error = e.message) }
            } finally {
                favoriteChangesRunning.update { it - 1 }
            }
        }
    }
}
