package com.markvoronin.immichswipe.feature.duplicates

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.markvoronin.immichswipe.core.AppLogger
import com.markvoronin.immichswipe.core.SessionManager
import com.markvoronin.immichswipe.core.util.rethrowIfCancelled
import com.markvoronin.immichswipe.data.api.DeleteAssetsRequest
import com.markvoronin.immichswipe.data.api.ImmichApi
import com.markvoronin.immichswipe.data.api.UpdateAssetsRequest
import com.markvoronin.immichswipe.data.local.entity.SwipeDecisionEntity
import com.markvoronin.immichswipe.data.repository.SessionRepository
import com.markvoronin.immichswipe.data.repository.SwipeDecisionRepository
import com.markvoronin.immichswipe.domain.model.Album
import com.markvoronin.immichswipe.domain.model.Asset
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class DuplicatesViewModel @Inject constructor(
    private val swipeDecisionRepository: SwipeDecisionRepository,
    private val sessionRepository: SessionRepository,
    private val sessionManager: SessionManager,
    private val bestShotAnalyzer: BestShotAnalyzer
) : ViewModel() {

    private val api: ImmichApi
        get() = sessionManager.api ?: error("No active API session")

    override fun onCleared() {
        // Free the native face model; it is reloaded lazily next time Best Shot is used.
        bestShotAnalyzer.release()
    }

    private val _uiState = MutableStateFlow(DuplicatesUiState())
    val uiState: StateFlow<DuplicatesUiState> = _uiState.asStateFlow()

    private var aiJob: Job? = null

    // The best shot analysis failed (a photo that can't be read, a dropped connection, ...): the screen says so.
    private val _analysisFailedChannel = Channel<Unit>(Channel.BUFFERED)
    val analysisFailedSignal = _analysisFailedChannel.receiveAsFlow()

    init {
        observeSavedDecisions()
        observeSession()
        loadDuplicates()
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
            sessionRepository.hasCompletedDuplicatesTutorial.collect { completed ->
                _uiState.update { it.copy(hasCompletedDuplicatesTutorial = completed) }
            }
        }
        viewModelScope.launch {
            sessionRepository.skipDeepAnalyzeConfirmation.collect { skip ->
                _uiState.update { it.copy(skipDeepAnalyzeConfirmation = skip) }
            }
        }
        viewModelScope.launch {
            sessionRepository.playbackBehavior.collect { behavior ->
                _uiState.update { it.copy(playbackBehavior = behavior) }
            }
        }
        viewModelScope.launch {
            sessionRepository.showToolbarLabels.collect { show ->
                _uiState.update { it.copy(showToolbarLabels = show) }
            }
        }
    }

    fun skipDeepAnalyzeConfirmation() {
        viewModelScope.launch {
            sessionRepository.setSkipDeepAnalyzeConfirmation(true)
        }
    }

    fun completeDuplicatesTutorial() {
        viewModelScope.launch {
            sessionRepository.setHasCompletedDuplicatesTutorial(true)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeSavedDecisions() {
        viewModelScope.launch {
            sessionManager.sessionConfig
                .map { it?.userId ?: "" }
                .distinctUntilChanged()
                .flatMapLatest { userId ->
                    if (userId.isEmpty()) flowOf(emptyList())
                    else swipeDecisionRepository.getAllDecisionsForUser(userId)
                }.collect { savedDecisions ->
                    val decisionMap = savedDecisions.associate { entity ->
                        val d = when (entity.decision) {
                            "KEEP" -> DuplicateDecision.KEEP
                            "DELETE" -> DuplicateDecision.DELETE
                            else -> DuplicateDecision.NONE
                        }
                        entity.assetId to d
                    }.filterValues { it != DuplicateDecision.NONE }

                    _uiState.update { state ->
                        state.copy(decisions = decisionMap)
                    }
                }
        }
    }

    fun loadDuplicates() {
        viewModelScope.launch {
            fetchDuplicates()
        }
    }

    private suspend fun fetchDuplicates() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        try {
            // Fetch clusters directly from Immich API
            val duplicateClusters = api.getDuplicates()
            
            // Map to UI model and assign a unique ID to each cluster
            val mappedClusters = duplicateClusters.map { cluster ->
                DuplicateClusterUiModel(
                    clusterId = UUID.randomUUID().toString(),
                    assets = cluster.assets
                )
            }

            val sortedClusters = sortClusters(mappedClusters, _uiState.value.sortOrder)
            
            _uiState.update { 
                it.copy(
                    isLoading = false,
                    isSyncing = false,
                    clusters = sortedClusters,
                    selectedAutoSelectMode = null,
                    // Cluster ids are new on every load, so a filter snapshot no longer matches anything.
                    undecidedOnlyIds = null
                ) 
            }
        } catch (e: Exception) {
            e.rethrowIfCancelled()
            AppLogger.e("Duplicates", "Failed to load duplicates", e)
            _uiState.update { 
                it.copy(
                    isLoading = false, 
                    isSyncing = false,
                    error = e.message.orEmpty()
                ) 
            }
        }
    }

    fun toggleDecision(assetId: String) {
        val current = _uiState.value.decisions[assetId] ?: DuplicateDecision.NONE
        val next = when (current) {
            DuplicateDecision.NONE -> DuplicateDecision.KEEP
            DuplicateDecision.KEEP -> DuplicateDecision.DELETE
            DuplicateDecision.DELETE -> DuplicateDecision.NONE
        }
        setDecision(assetId, next)
    }

    fun setDecision(assetId: String, next: DuplicateDecision) {
        _uiState.update { state ->
            state.copy(
                decisions = state.decisions.toMutableMap().apply { put(assetId, next) }
            )
        }

        viewModelScope.launch {
            val userId = sessionManager.getUserId() ?: return@launch
            val asset = _uiState.value.clusters.flatMap { it.assets }.find { it.id == assetId }
            val fileSize = asset?.exifInfo?.fileSizeInBytes
            when (next) {
                DuplicateDecision.KEEP -> swipeDecisionRepository.saveDecision(
                    assetId = assetId,
                    albumId = Album.VIRTUAL_DUPLICATES_ID,
                    userId = userId,
                    decision = "KEEP",
                    fileSize = fileSize
                )
                DuplicateDecision.DELETE -> swipeDecisionRepository.saveDecision(
                    assetId = assetId,
                    albumId = Album.VIRTUAL_DUPLICATES_ID,
                    userId = userId,
                    decision = "DELETE",
                    fileSize = fileSize
                )
                DuplicateDecision.NONE -> swipeDecisionRepository.removeDecision(
                    assetId = assetId,
                    userId = userId
                )
            }
        }
    }

    fun setClusterDecisions(cluster: DuplicateClusterUiModel, targetDecision: DuplicateDecision) {
        val assetIds = cluster.assets.map { it.id }
        if (assetIds.isEmpty()) return

        val currentDecisions = _uiState.value.decisions
        val allTarget = assetIds.all { currentDecisions[it] == targetDecision }
        val newDecision = if (allTarget) DuplicateDecision.NONE else targetDecision

        _uiState.update { state ->
            val updatedMap = state.decisions.toMutableMap()
            assetIds.forEach { assetId ->
                if (newDecision == DuplicateDecision.NONE) {
                    updatedMap.remove(assetId)
                } else {
                    updatedMap[assetId] = newDecision
                }
            }
            state.copy(decisions = updatedMap)
        }

        viewModelScope.launch {
            val userId = sessionManager.getUserId() ?: return@launch
            val allAssetsMap = _uiState.value.clusters.flatMap { it.assets }.associateBy { it.id }

            if (newDecision == DuplicateDecision.NONE) {
                swipeDecisionRepository.removeDecisions(assetIds, userId)
            } else {
                val entities = assetIds.map { assetId ->
                    val asset = allAssetsMap[assetId]
                    SwipeDecisionEntity(
                        assetId = assetId,
                        albumId = Album.VIRTUAL_DUPLICATES_ID,
                        userId = userId,
                        decision = newDecision.name,
                        fileSize = asset?.exifInfo?.fileSizeInBytes,
                        createdAt = System.currentTimeMillis()
                    )
                }
                swipeDecisionRepository.saveDecisions(entities)
            }
        }
    }

    fun clearAllDecisions() {
        // Decisions are loaded for the whole user; only clear the ones for assets in duplicate clusters
        val clusterAssetIds = _uiState.value.clusters.flatMap { cluster -> cluster.assets.map { it.id } }.toSet()
        val currentDecidedAssetIds = _uiState.value.decisions.keys.filter { it in clusterAssetIds }
        _uiState.update { state ->
            state.copy(
                decisions = state.decisions - currentDecidedAssetIds.toSet(),
                selectedAutoSelectMode = null
            )
        }
        viewModelScope.launch {
            val userId = sessionManager.getUserId() ?: return@launch
            if (currentDecidedAssetIds.isNotEmpty()) {
                swipeDecisionRepository.removeDecisions(currentDecidedAssetIds, userId)
            }
        }
    }

    fun toggleFavorite(asset: Asset) {
        viewModelScope.launch {
            val currentFav = _uiState.value.isFavorite(asset)
            val newFav = !currentFav

            _uiState.update { state ->
                val newFavorites = state.favorites.toMutableMap().apply { put(asset.id, newFav) }
                val newDecisions = state.decisions.toMutableMap()
                
                if (newFav) {
                    newDecisions[asset.id] = DuplicateDecision.KEEP
                }
                
                state.copy(
                    favorites = newFavorites,
                    decisions = newDecisions
                )
            }
            
            if (newFav) {
                val userId = sessionManager.getUserId()
                if (userId != null) {
                    swipeDecisionRepository.saveDecision(
                        assetId = asset.id,
                        albumId = Album.VIRTUAL_DUPLICATES_ID,
                        userId = userId,
                        decision = "KEEP",
                        fileSize = asset.exifInfo?.fileSizeInBytes
                    )
                }
            }

            try {
                api.updateAssets(
                    UpdateAssetsRequest(
                        ids = listOf(asset.id),
                        isFavorite = newFav
                    )
                )
                // An older favorite still waiting from an album would undo this one at the next sync.
                sessionManager.getUserId()?.let { swipeDecisionRepository.removePendingFavorites(listOf(asset.id), it) }
            } catch (e: Exception) {
                e.rethrowIfCancelled()
                AppLogger.e("Duplicates", "Failed to update favorite status", e)
                _uiState.update { state ->
                    state.copy(
                        favorites = state.favorites.toMutableMap().apply { put(asset.id, currentFav) }
                    )
                }
            }
        }
    }

    fun syncDeletions() {
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true) }
            try {
                // The decision map holds every decision of the user, including ones made in albums. Only the
                // assets shown here are synced, matching what the confirmation dialog counted.
                val clusterAssetIds = _uiState.value.clusters.flatMap { cluster -> cluster.assets.map { it.id } }.toSet()
                val currentDecisions = _uiState.value.decisions.filterKeys { it in clusterAssetIds }
                val toDeleteSet = currentDecisions.filter { it.value == DuplicateDecision.DELETE }.keys.toSet()
                val toKeepSet = currentDecisions.filter { it.value == DuplicateDecision.KEEP }.keys.toSet()

                AppLogger.i("Duplicates", "Syncing duplicate resolutions: ${toDeleteSet.size} to delete, ${toKeepSet.size} to keep")

                if (toDeleteSet.isNotEmpty()) {
                    val allAssets = _uiState.value.clusters.flatMap { it.assets }
                    val assetsToDelete = allAssets.filter { it.id in toDeleteSet }
                    
                    val deletedCount = assetsToDelete.size
                    val bytesSaved = assetsToDelete.sumOf { it.exifInfo?.fileSizeInBytes ?: 0L }

                    api.deleteAssets(DeleteAssetsRequest(ids = toDeleteSet.toList(), force = false))

                    val userId = sessionManager.getUserId()
                    if (userId != null) {
                        // Remove deleted assets from decisions DB
                        swipeDecisionRepository.removeDecisions(toDeleteSet.toList(), userId)

                        // Decisions cover every album and stay after a sync: count only the kept ones still pending
                        val pendingIds = swipeDecisionRepository.getUnsyncedAssetIds(userId).toHashSet()
                        val newKeptCount = toKeepSet.count { it in pendingIds }

                        // Mark kept assets as synced
                        if (toKeepSet.isNotEmpty()) {
                            swipeDecisionRepository.markAsSynced(toKeepSet.toList(), userId, DuplicateDecision.KEEP.name)
                        }

                        // Save sync history
                        swipeDecisionRepository.saveSyncHistory(
                            userId = userId,
                            deletedCount = deletedCount,
                            bytesSaved = bytesSaved,
                            keptCount = newKeptCount,
                            archivedCount = 0,
                            lockedCount = 0
                        )
                    }
                } else {
                    val userId = sessionManager.getUserId()
                    if (userId != null && toKeepSet.isNotEmpty()) {
                        swipeDecisionRepository.markAsSynced(toKeepSet.toList(), userId, DuplicateDecision.KEEP.name)
                    }
                }
                
                AppLogger.i("Duplicates", "Successfully synced duplicate deletions")
                // Refresh list after successful deletion
                fetchDuplicates()
            } catch (e: Exception) {
                e.rethrowIfCancelled()
                AppLogger.e("Duplicates", "Failed to sync deletions", e)
                _uiState.update { 
                    it.copy(
                        isSyncing = false, 
                        error = e.message.orEmpty()
                    ) 
                }
            } finally {
                _uiState.update { it.copy(isSyncing = false) }
            }
        }
    }
    
    fun toggleDeleteConfirmation(show: Boolean) {
        _uiState.update { it.copy(showDeleteConfirmation = show) }
    }

    fun toggleResetConfirmation(show: Boolean) {
        _uiState.update { it.copy(showResetConfirmation = show) }
    }

    fun resetDecisions() {
        clearAllDecisions()
    }

    /** Shows only the clusters that have undecided photos right now; they stay listed once sorted, until toggled off. */
    fun toggleUndecidedOnly() {
        _uiState.update { state ->
            if (state.undecidedOnlyIds != null) {
                state.copy(undecidedOnlyIds = null)
            } else {
                state.copy(undecidedOnlyIds = state.clusters.filter { state.hasUndecided(it) }.map { it.clusterId }.toSet())
            }
        }
    }

    suspend fun loadAlbumNames(assetId: String): List<String> = try {
        api.getAlbumsForAsset(assetId).filter { !it.isVirtual }.map { it.albumName }
    } catch (e: Exception) {
        e.rethrowIfCancelled()
        AppLogger.e("Duplicates", "Failed to load albums for asset", e)
        emptyList()
    }

    /** Runs [mode] on every cluster, or with [onlyUndecidedGroups] only on clusters that have no decisions yet. */
    fun applyAutoSelect(mode: AutoSelectMode, onlyUndecidedGroups: Boolean) {
        when (mode) {
            AutoSelectMode.KEEP_LARGEST -> autoSelect(keepLargest = true, onlyUndecidedGroups)
            AutoSelectMode.KEEP_SMALLEST -> autoSelect(keepLargest = false, onlyUndecidedGroups)
            AutoSelectMode.KEEP_BEST_SHOT_AUTO -> autoSelectBestShot(BestShotAnalyzer.BestShotMode.AUTO, onlyUndecidedGroups)
            AutoSelectMode.KEEP_BEST_SHOT_SINGLE -> autoSelectBestShot(BestShotAnalyzer.BestShotMode.SINGLE_BEST, onlyUndecidedGroups)
            AutoSelectMode.KEEP_BEST_SHOT_TOP_2 -> autoSelectBestShot(BestShotAnalyzer.BestShotMode.TOP_2, onlyUndecidedGroups)
            AutoSelectMode.KEEP_BEST_SHOT_TOP_3 -> autoSelectBestShot(BestShotAnalyzer.BestShotMode.TOP_3, onlyUndecidedGroups)
        }
    }

    private fun autoSelectTargets(onlyUndecidedGroups: Boolean): List<DuplicateClusterUiModel> {
        val state = _uiState.value
        return if (onlyUndecidedGroups) state.clusters.filter { !state.hasDecisions(it) } else state.clusters
    }

    /** Stores the decisions of [clusters]' assets; the decision map also holds the user's decisions outside duplicates. */
    private suspend fun saveClusterDecisions(clusters: List<DuplicateClusterUiModel>, decisions: Map<String, DuplicateDecision>) {
        val userId = sessionManager.getUserId() ?: return
        val entities = clusters.flatMap { it.assets }.mapNotNull { asset ->
            val decision = decisions[asset.id]
            if (decision == null || decision == DuplicateDecision.NONE) null
            else SwipeDecisionEntity(
                assetId = asset.id,
                albumId = Album.VIRTUAL_DUPLICATES_ID,
                userId = userId,
                decision = decision.name,
                fileSize = asset.exifInfo?.fileSizeInBytes,
                createdAt = System.currentTimeMillis()
            )
        }
        if (entities.isNotEmpty()) {
            swipeDecisionRepository.saveDecisions(entities)
        }
    }

    fun autoSelect(keepLargest: Boolean, onlyUndecidedGroups: Boolean = false) {
        val newDecisions = _uiState.value.decisions.toMutableMap()
        val targets = autoSelectTargets(onlyUndecidedGroups)
        targets.forEach { cluster ->
            val photosOnly = cluster.assets.filter { !it.type.equals("VIDEO", ignoreCase = true) }
            val sorted = if (keepLargest) {
                photosOnly.sortedWith(
                    compareByDescending<Asset> { it.exifInfo?.fileSizeInBytes ?: 0L }
                        .thenByDescending { (it.exifInfo?.imageWidth ?: 0) * (it.exifInfo?.imageHeight ?: 0) }
                )
            } else {
                // Items with 0L size (unknown) should probably go to the bottom of "smallest"
                photosOnly.sortedWith(compareBy<Asset> { if ((it.exifInfo?.fileSizeInBytes ?: 0L) == 0L) Long.MAX_VALUE else it.exifInfo!!.fileSizeInBytes }.thenBy { it.fileCreatedAt })
            }
            
            val toKeep = sorted.firstOrNull()
            cluster.assets.forEach { asset ->
                if (asset.type.equals("VIDEO", ignoreCase = true)) {
                    return@forEach // Skip videos, don't mark as KEEP or DELETE
                }
                if (_uiState.value.isFavorite(asset)) {
                    newDecisions[asset.id] = DuplicateDecision.KEEP
                } else if (toKeep != null) {
                    newDecisions[asset.id] = if (asset.id == toKeep.id) DuplicateDecision.KEEP else DuplicateDecision.DELETE
                }
            }
        }
        val mode = if (keepLargest) AutoSelectMode.KEEP_LARGEST else AutoSelectMode.KEEP_SMALLEST
        _uiState.update { state ->
            state.copy(
                decisions = newDecisions,
                selectedAutoSelectMode = mode
            )
        }

        viewModelScope.launch {
            saveClusterDecisions(targets, newDecisions)
        }
    }

    fun autoSelectBestShot(
        mode: BestShotAnalyzer.BestShotMode = BestShotAnalyzer.BestShotMode.AUTO,
        onlyUndecidedGroups: Boolean = false
    ) {
        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            _uiState.update { it.copy(isAnalyzingAi = true) }
            try {
                val clusters = autoSelectTargets(onlyUndecidedGroups)
                val newDecisions = _uiState.value.decisions.toMutableMap()

                clusters.forEachIndexed { index, cluster ->
                    ensureActive()
                    _uiState.update { it.copy(aiProgress = index + 1 to clusters.size) }
                    
                    val photosOnly = cluster.assets.filter { !it.type.equals("VIDEO", ignoreCase = true) }
                    val scores = bestShotAnalyzer.analyzeCluster(
                        photosOnly,
                        _uiState.value.baseUrl
                    )
                    ensureActive()

                    val keptAssetIds = bestShotAnalyzer.selectKeptAssetIds(scores, mode)

                    applyBestShot(newDecisions, cluster, keptAssetIds)
                }

                val autoSelectMode = when (mode) {
                    BestShotAnalyzer.BestShotMode.SINGLE_BEST -> AutoSelectMode.KEEP_BEST_SHOT_SINGLE
                    BestShotAnalyzer.BestShotMode.AUTO -> AutoSelectMode.KEEP_BEST_SHOT_AUTO
                    BestShotAnalyzer.BestShotMode.TOP_2 -> AutoSelectMode.KEEP_BEST_SHOT_TOP_2
                    BestShotAnalyzer.BestShotMode.TOP_3 -> AutoSelectMode.KEEP_BEST_SHOT_TOP_3
                }

                _uiState.update { 
                    it.copy(
                        decisions = newDecisions,
                        selectedAutoSelectMode = autoSelectMode,
                        isAnalyzingAi = false,
                        aiProgress = null
                    )
                }

                saveClusterDecisions(clusters, newDecisions)
            } catch (e: Exception) {
                e.rethrowIfCancelled()
                AppLogger.e("DuplicatesVM", "Best shot analysis failed", e)
                _analysisFailedChannel.trySend(Unit)
            } finally {
                withContext(NonCancellable) {
                    _uiState.update { 
                        it.copy(
                            isAnalyzingAi = false,
                            aiProgress = null
                        )
                    }
                }
            }
        }
    }

    /** Re-runs the best shot pick for one cluster on the full-size originals, keeping only the single best shot. */
    fun deepAnalyzeCluster(cluster: DuplicateClusterUiModel) {
        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            _uiState.update { it.copy(isAnalyzingAi = true, aiProgress = null) }
            try {
                val photosOnly = cluster.assets.filter { !it.type.equals("VIDEO", ignoreCase = true) }
                val scores = bestShotAnalyzer.analyzeClusterDeep(photosOnly, _uiState.value.baseUrl)
                ensureActive()

                val newDecisions = _uiState.value.decisions.toMutableMap()
                val keptAssetIds = bestShotAnalyzer.selectKeptAssetIds(scores, BestShotAnalyzer.BestShotMode.SINGLE_BEST)
                applyBestShot(newDecisions, cluster, keptAssetIds)
                _uiState.update { it.copy(decisions = newDecisions) }

                val userId = sessionManager.getUserId() ?: return@launch
                val entitiesToSave = cluster.assets.mapNotNull { asset ->
                    val decision = newDecisions[asset.id]
                    if (decision == null || decision == DuplicateDecision.NONE) null
                    else {
                        SwipeDecisionEntity(
                            assetId = asset.id,
                            albumId = Album.VIRTUAL_DUPLICATES_ID,
                            userId = userId,
                            decision = decision.name,
                            fileSize = asset.exifInfo?.fileSizeInBytes,
                            createdAt = System.currentTimeMillis()
                        )
                    }
                }
                if (entitiesToSave.isNotEmpty()) {
                    swipeDecisionRepository.saveDecisions(entitiesToSave)
                }
            } catch (e: Exception) {
                e.rethrowIfCancelled()
                AppLogger.e("DuplicatesVM", "Deep analysis of a cluster failed", e)
                _analysisFailedChannel.trySend(Unit)
            } finally {
                withContext(NonCancellable) {
                    _uiState.update { it.copy(isAnalyzingAi = false) }
                }
            }
        }
    }

    private fun applyBestShot(
        decisions: MutableMap<String, DuplicateDecision>,
        cluster: DuplicateClusterUiModel,
        keptAssetIds: Set<String>
    ) {
        cluster.assets.forEach { asset ->
            if (asset.type.equals("VIDEO", ignoreCase = true)) {
                return@forEach // Skip videos, don't mark as KEEP or DELETE
            }
            if (_uiState.value.isFavorite(asset)) {
                decisions[asset.id] = DuplicateDecision.KEEP
            } else if (keptAssetIds.isNotEmpty()) {
                decisions[asset.id] = if (asset.id in keptAssetIds) DuplicateDecision.KEEP else DuplicateDecision.DELETE
            }
        }
    }

    fun cancelBestShotAnalysis() {
        aiJob?.cancel()
        aiJob = null
        _uiState.update { 
            it.copy(
                isAnalyzingAi = false,
                aiProgress = null
            )
        }
    }

    fun setSortOrder(sortOrder: DuplicatesSortOrder) {
        _uiState.update { state ->
            val sortedClusters = sortClusters(state.clusters, sortOrder)
            state.copy(
                sortOrder = sortOrder,
                clusters = sortedClusters
            )
        }
    }

    private fun sortClusters(
        clusters: List<DuplicateClusterUiModel>,
        sortOrder: DuplicatesSortOrder
    ): List<DuplicateClusterUiModel> {
        val clusterComparator: Comparator<DuplicateClusterUiModel> = when (sortOrder) {
            DuplicatesSortOrder.CLUSTER_SIZE -> {
                compareByDescending<DuplicateClusterUiModel> { it.assets.size }
                    .thenByDescending { cluster -> cluster.assets.sumOf { it.exifInfo?.fileSizeInBytes ?: 0L } }
            }
            DuplicatesSortOrder.PHOTOS_FIRST -> {
                compareByDescending<DuplicateClusterUiModel> { cluster ->
                    cluster.assets.any { !it.type.equals("VIDEO", ignoreCase = true) }
                }
                .thenByDescending { cluster ->
                    cluster.assets.count { !it.type.equals("VIDEO", ignoreCase = true) }
                }
                .thenByDescending { it.assets.size }
                .thenByDescending { cluster -> cluster.assets.sumOf { it.exifInfo?.fileSizeInBytes ?: 0L } }
            }
            DuplicatesSortOrder.VIDEOS_FIRST -> {
                compareByDescending<DuplicateClusterUiModel> { cluster ->
                    cluster.assets.any { it.type.equals("VIDEO", ignoreCase = true) }
                }
                .thenByDescending { cluster ->
                    cluster.assets.count { it.type.equals("VIDEO", ignoreCase = true) }
                }
                .thenByDescending { it.assets.size }
                .thenByDescending { cluster -> cluster.assets.sumOf { it.exifInfo?.fileSizeInBytes ?: 0L } }
            }
        }

        val assetComparator: Comparator<Asset> = when (sortOrder) {
            DuplicatesSortOrder.CLUSTER_SIZE -> {
                compareByDescending<Asset> { it.exifInfo?.fileSizeInBytes ?: 0L }
                    .thenByDescending { (it.exifInfo?.imageWidth ?: 0) * (it.exifInfo?.imageHeight ?: 0) }
            }
            DuplicatesSortOrder.PHOTOS_FIRST -> {
                compareByDescending<Asset> { !it.type.equals("VIDEO", ignoreCase = true) }
                    .thenByDescending { it.exifInfo?.fileSizeInBytes ?: 0L }
                    .thenByDescending { (it.exifInfo?.imageWidth ?: 0) * (it.exifInfo?.imageHeight ?: 0) }
            }
            DuplicatesSortOrder.VIDEOS_FIRST -> {
                compareByDescending<Asset> { it.type.equals("VIDEO", ignoreCase = true) }
                    .thenByDescending { it.exifInfo?.fileSizeInBytes ?: 0L }
                    .thenByDescending { (it.exifInfo?.imageWidth ?: 0) * (it.exifInfo?.imageHeight ?: 0) }
            }
        }

        return clusters
            .map { cluster ->
                cluster.copy(assets = cluster.assets.sortedWith(assetComparator))
            }
            .sortedWith(clusterComparator)
    }
}