package com.markvoronin.immichswipe.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.markvoronin.immichswipe.core.AppLogger
import com.markvoronin.immichswipe.core.SessionManager
import com.markvoronin.immichswipe.core.util.rethrowIfCancelled
import com.markvoronin.immichswipe.core.util.runCatchingCancellable
import com.markvoronin.immichswipe.data.api.missingPermission
import com.markvoronin.immichswipe.data.local.dao.DecisionCounts
import com.markvoronin.immichswipe.data.repository.AccountRepository
import com.markvoronin.immichswipe.data.repository.AlbumRepository
import com.markvoronin.immichswipe.data.repository.AssetRepository
import com.markvoronin.immichswipe.data.repository.OtherOwners
import com.markvoronin.immichswipe.data.repository.SessionRepository
import com.markvoronin.immichswipe.data.repository.SwipeDecisionRepository
import com.markvoronin.immichswipe.data.repository.UserRepository
import com.markvoronin.immichswipe.domain.model.AccountSummary
import com.markvoronin.immichswipe.domain.model.Album
import com.markvoronin.immichswipe.domain.model.ApiKeyPermissions
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectIndexed
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds


@HiltViewModel
class HomeViewModel @Inject constructor(
    private val sessionRepository: SessionRepository,
    private val albumRepository: AlbumRepository,
    private val swipeDecisionRepository: SwipeDecisionRepository,
    private val assetRepository: AssetRepository,
    private val accountRepository: AccountRepository,
    private val userRepository: UserRepository,
    private val sessionManager: SessionManager,
    private val otherOwners: OtherOwners
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            sessionRepository.playbackBehavior.collect { behavior ->
                _uiState.update { it.copy(playbackBehavior = behavior) }
            }
        }
        viewModelScope.launch {
            sessionRepository.themeMode.collect { theme ->
                _uiState.update { it.copy(themeMode = theme) }
            }
        }

        viewModelScope.launch {
            // The DataStore flow re-emits on every settings write, so only react to real changes. The first
            // value is already used by the load that the session starts, so it doesn't refresh.
            sessionRepository.includeArchived.distinctUntilChanged().collectIndexed { index, include ->
                _uiState.update { it.copy(includeArchived = include) }
                if (index > 0) refreshAlbums()
            }
        }

        @OptIn(ExperimentalCoroutinesApi::class)
        viewModelScope.launch {
            // Which photos of shared albums count depends on whose can be sorted. Here too, the session's load uses the
            // first value.
            sessionManager.sessionConfig
                .map { it?.userId }
                .distinctUntilChanged()
                .flatMapLatest { userId ->
                    if (userId == null) emptyFlow()
                    else otherOwners.names(userId).map { it.keys }.distinctUntilChanged().drop(1)
                }.collect { refreshAlbums() }
        }

        viewModelScope.launch {
            sessionRepository.sortOrder.collect { order ->
                _uiState.update { it.copy(sortOrder = order) }
            }
        }

        viewModelScope.launch {
            sessionRepository.defaultLayoutGrid.collect { isGrid ->
                _uiState.update { it.copy(isGridView = isGrid) }
            }
        }


        viewModelScope.launch {
            sessionManager.connectionStatus.collect { status ->
                _uiState.update { it.copy(connectionStatus = status) }
            }
        }

        viewModelScope.launch {
            sessionManager.sessionConfig.collect { config ->
                if (config != null) {
                    _uiState.update {
                        // This view model outlives a switch to another account: left open, the login page would be back
                        // on returning to this one.
                        val state = it.copy(baseUrl = config.baseUrl, isLoggingInToAnotherAccount = false)
                        // Already loading, so that nothing takes the empty state for the new account's albums.
                        if (it.user?.id != config.userId) state.withoutAccountData().copy(isLoading = true) else state
                    }
                    loadUser()
                } else {
                    _uiState.update { it.copy(baseUrl = "").withoutAccountData() }
                }
            }
        }

        @OptIn(ExperimentalCoroutinesApi::class)
        viewModelScope.launch {
            sessionManager.sessionConfig
                .map { it?.userId ?: "" }
                .distinctUntilChanged()
                .flatMapLatest { userId ->
                    if (userId.isEmpty()) flowOf(Triple(0, 0, emptyList()))
                    else combine(
                        swipeDecisionRepository.getGlobalUniqueTreatedCount(userId),
                        swipeDecisionRepository.getGlobalUnsyncedCount(userId),
                        swipeDecisionRepository.getAllAlbumDecisionCounts(userId)
                    ) { globalTreatedCount, globalUnsyncedCount, albumStats ->
                        Triple(globalTreatedCount, globalUnsyncedCount, albumStats)
                    }
                }.collect { (globalTreatedCount, globalUnsyncedCount, albumStats) ->
                    val treatedMap = albumStats.associateBy { it.albumId }.mapValues { it.value.totalCount }.toMutableMap()
                    val unsyncedMap = albumStats.associateBy { it.albumId }.mapValues { it.value.unsyncedCount }.toMutableMap()
                    
                    treatedMap[Album.VIRTUAL_ALL_ID] = globalTreatedCount
                    unsyncedMap[Album.VIRTUAL_ALL_ID] = globalUnsyncedCount
                    
                    _uiState.update { 
                        it.copy(
                            albumTreatedCounts = treatedMap,
                            albumUnsyncedChanges = unsyncedMap
                        )
                    }
                }
        }

        @OptIn(ExperimentalCoroutinesApi::class)
        viewModelScope.launch {
            sessionManager.sessionConfig
                .map { it?.userId ?: "" }
                .distinctUntilChanged()
                .flatMapLatest { userId ->
                    if (userId.isEmpty()) flowOf(emptySet()) else sessionRepository.nothingToSortAlbumIds(userId)
                }.collect { albumIds ->
                    _uiState.update { it.copy(nothingToSortAlbumIds = albumIds) }
                }
        }

        @OptIn(ExperimentalCoroutinesApi::class)
        viewModelScope.launch {
            sessionManager.sessionConfig
                .map { it?.userId ?: "" }
                .distinctUntilChanged()
                .flatMapLatest { userId ->
                    if (userId.isEmpty()) flowOf(Pair(emptyList(), DecisionCounts(0, 0)))
                    else combine(
                        swipeDecisionRepository.getSyncHistory(userId),
                        swipeDecisionRepository.getDecisionCounts(userId)
                    ) { history, decisionCounts ->
                        Pair(history, decisionCounts)
                    }
                }.collect { (history, decisionCounts) ->
                    val now = System.currentTimeMillis()
                    val oneWeekAgo = now - (7 * 24 * 60 * 60 * 1000L)
                    
                    val weeklyHistory = history.filter { it.timestamp >= oneWeekAgo }

                    val totalDeleted = history.sumOf { it.deletedCount }
                    val totalBytes = history.sumOf { it.bytesSaved }
                    val totalLocked = history.sumOf { it.lockedCount }
                    
                    // Kept and archived assets keep their decision row after a sync, so the rows are the
                    // source of truth; summing the per-sync history counted them again on every sync.
                    val totalKept = decisionCounts.keptCount
                    val totalArchived = decisionCounts.archivedCount
                    
                    val weeklyDeleted = weeklyHistory.sumOf { it.deletedCount }
                    val weeklyBytes = weeklyHistory.sumOf { it.bytesSaved }

                    _uiState.update {
                        it.copy(
                            stats = it.stats.copy(
                                totalDeleted = totalDeleted,
                                totalBytesSaved = totalBytes,
                                totalKept = totalKept,
                                totalArchived = totalArchived,
                                totalLocked = totalLocked,
                                weeklyDeleted = weeklyDeleted,
                                weeklyBytesSaved = weeklyBytes
                            )
                        )
                    }
                }
        }

        viewModelScope.launch {
            // The albums load long after the history above, so their counts follow the album list itself.
            _uiState.map { Triple(it.albums, it.albumTreatedCounts, it.nothingToSortAlbumIds) }
                .distinctUntilChanged()
                .collect {
                    _uiState.update { state ->
                        state.copy(
                            stats = state.stats.copy(
                                totalAlbums = state.albums.size,
                                completedAlbums = state.albums.count { state.statusOf(it) == AlbumStatus.COMPLETED }
                            )
                        )
                    }
                }
        }

        viewModelScope.launch {
            accountRepository.allAccounts.collect { accounts ->
                _uiState.update { state ->
                    state.copy(savedAccounts = accounts.map {
                        AccountSummary(it.userId, it.baseUrl, it.userName, it.userEmail, it.avatarColor, it.lastActive)
                    })
                }
            }
        }

        viewModelScope.launch {
            sessionRepository.backupWarningShown.collect { shown ->
                _uiState.update { it.copy(showBackupWarning = !shown) }
            }
        }
        showUnseenNews()
    }

    private fun HomeUiState.withoutAccountData() = copy(
        user = null,
        albums = emptyList(),
        allAssetsCount = 0,
        orphansCount = 0,
        duplicatesCount = 0,
        albumTreatedCounts = emptyMap(),
        albumUnsyncedChanges = emptyMap(),
        selectedAlbumIds = emptySet()
    )

    /**
     * The running load. [loadUser] and [refreshAlbums] share it: a new load cancels the previous one and
     * waits for it to finish, so a slow, older run can't overwrite newer data or reset the new run's spinner.
     */
    private var loadJob: Job? = null

    private fun launchLoad(block: suspend () -> Unit) {
        val previous = loadJob
        loadJob = viewModelScope.launch {
            previous?.cancelAndJoin()
            block()
        }
    }

    fun loadUser() = launchLoad {
        _uiState.update { it.copy(isLoading = true) }
        try {
            AppLogger.d("Home", "Loading user data and albums")

            val user = userRepository.getCurrentUser()
            _uiState.update { it.copy(user = user) }

            loadAlbumsAndCounts(user.id) { it.copy(isLoading = false, error = null, missingPermissions = emptyList()) }
        } catch (e: Exception) {
            e.rethrowIfCancelled()
            AppLogger.e("Home", "Error during initial loading", e)
            val missing = missingPermissionsFor(e)
            _uiState.update {
                it.copy(
                    error = e.message.orEmpty(),
                    missingPermissions = missing,
                    isLoading = false
                )
            }
        } finally {
            // Also when cancelled by a newer load, which sets its own flag after this has run.
            _uiState.update { it.copy(isLoading = false) }
        }
    }

    // A 403 means the API key lacks a permission: name the missing ones instead of showing "HTTP 403".
    private suspend fun missingPermissionsFor(e: Exception): List<String> {
        if ((e as? retrofit2.HttpException)?.code() != 403) return emptyList()
        val granted = userRepository.getApiKeyPermissions() ?: return emptyList()
        return ApiKeyPermissions.missing(granted)
    }

    fun refreshAlbums() = launchLoad {
        _uiState.update { it.copy(isRefreshing = true) }
        try {
            val startTime = System.currentTimeMillis()

            // A refresh can cancel the first load before it got the user, so fetch it here then.
            val user = _uiState.value.user ?: userRepository.getCurrentUser().also { user ->
                _uiState.update { it.copy(user = user) }
            }

            loadAlbumsAndCounts(user.id)

            val duration = System.currentTimeMillis() - startTime
            if (duration < 800) {
                delay((800 - duration).milliseconds)
            }

            _uiState.update { it.copy(isRefreshing = false, error = null, missingPermissions = emptyList()) }
        } catch (e: Exception) {
            e.rethrowIfCancelled()
            AppLogger.e("Home", "Error in refreshAlbums", e)
        } finally {
            _uiState.update { it.copy(isRefreshing = false) }
        }
    }

    /**
     * For coming back to the home screen. Loads the albums if there are none, e.g. after an earlier failure,
     * and never on top of a running load. When photos or albums were changed in the meantime, the counts are
     * brought up to date without showing a refresh.
     */
    fun refreshAlbumsOnReturn() {
        if (_uiState.value.albums.isEmpty()) {
            if (loadJob?.isActive != true) refreshAlbums()
        } else if (changeCount() != loadedChangeCount) {
            launchLoad {
                try {
                    _uiState.value.user?.let { loadAlbumsAndCounts(it.id) }
                } catch (e: Exception) {
                    e.rethrowIfCancelled()
                    AppLogger.w("Home", "Could not update the counts: ${e.message}")
                }
            }
        }
    }

    /** What [changeCount] was when the albums and counts now on screen were requested. */
    private var loadedChangeCount = 0

    private fun changeCount() = assetRepository.changeCount + albumRepository.changeCount

    /**
     * Loads the albums and the virtual album counts. [onRawLoaded] is applied with the raw albums, before
     * the slower count refinement.
     */
    private suspend fun loadAlbumsAndCounts(userId: String, onRawLoaded: (HomeUiState) -> HomeUiState = { it }) {
        val changeCount = changeCount()
        // Read the setting itself: the state may not have its first value yet.
        val includeArchived = sessionRepository.includeArchived.first()

        // Without their owner's key, changes to other people's photos could never be sent and would stay pending forever.
        val otherOwnerIds = otherOwners.names(userId).first().keys
        runCatchingCancellable { swipeDecisionRepository.forgetOthersPhotos(userId, otherOwnerIds) }
            .onFailure { AppLogger.w("Home", "Could not forget the decisions on other people's photos: ${it.message}") }

        coroutineScope {
            val allCountDeferred = async { assetRepository.getTotalAssetCount(includeArchived) }
            val orphansCountDeferred = async { assetRepository.getOrphansCount(includeArchived) }
            val duplicatesCountDeferred = async { assetRepository.getDuplicatesCount() }

            val rawAlbums = albumRepository.getAlbumsRaw()
            AppLogger.i("Home", "Raw album list retrieved: ${rawAlbums.size}")

            val allCount = allCountDeferred.await()
            val orphansCount = orphansCountDeferred.await()
            val duplicatesCount = duplicatesCountDeferred.await()
            _uiState.update {
                // Until the new counts are in, the last ones are closer than the raw ones: those would briefly move
                // a finished shared album back to "In progress".
                val lastCounts = it.albums.associate { album -> album.id to album.assetCount }
                onRawLoaded(
                    it.copy(
                        albums = rawAlbums.map { album -> album.copy(assetCount = lastCounts[album.id] ?: album.assetCount) },
                        allAssetsCount = allCount.getOrDefault(it.allAssetsCount),
                        orphansCount = orphansCount.getOrDefault(it.orphansCount),
                        duplicatesCount = duplicatesCount.getOrDefault(it.duplicatesCount)
                    )
                )
            }

            val refined = albumRepository.refineAlbumCounts(rawAlbums, userId, includeArchived)
            _uiState.update { it.copy(albums = refined.albums) }
            loadedChangeCount = changeCount
            recordNothingToSort(refined.nothingToSort, userId)
        }
    }

    /** Saves which albums hold none of the user's photos, as opening them would. */
    private suspend fun recordNothingToSort(nothingToSort: Map<String, Boolean>, userId: String) {
        if (nothingToSort.isEmpty()) return
        // Read the saved ids themselves: the state may not have them yet.
        val recorded = sessionRepository.nothingToSortAlbumIds(userId).first()
        nothingToSort.filter { (albumId, value) -> value != albumId in recorded }.forEach { (albumId, value) ->
            runCatchingCancellable { sessionRepository.setNothingToSort(userId, albumId, value) }
                .onFailure { AppLogger.w("Home", "Could not record whether $albumId has anything to sort: ${it.message}") }
        }
    }

    fun onAlbumSelected(album: Album) {
        _uiState.update { 
            it.copy(selectedAlbum = album, currentTab = HomeTab.SWIPE, previousTab = HomeTab.HOME)
        }
    }

    fun toggleAlbumSelection(album: Album) {
        _uiState.update { state ->
            when {
                !state.canDelete(album) -> state
                album.id in state.selectedAlbumIds -> state.copy(selectedAlbumIds = state.selectedAlbumIds - album.id)
                else -> state.copy(selectedAlbumIds = state.selectedAlbumIds + album.id)
            }
        }
    }

    fun clearAlbumSelection() = _uiState.update { it.copy(selectedAlbumIds = emptySet()) }

    fun requestAlbumDeletion() = _uiState.update {
        if (it.selectedAlbums.isEmpty()) it else it.copy(albumDeletion = AlbumDeletion())
    }

    fun dismissAlbumDeletion() = _uiState.update {
        if (it.albumDeletion?.isRunning == true) it else it.copy(albumDeletion = null)
    }

    /** Deletes the selected albums, but not their photos. Those that fail stay selected, to try again. */
    fun deleteSelectedAlbums() {
        val state = _uiState.value
        if (state.albumDeletion == null || state.albumDeletion.isRunning) return
        val ids = state.selectedAlbums.map { it.id }
        _uiState.update { it.copy(albumDeletion = AlbumDeletion(isRunning = true)) }
        viewModelScope.launch {
            val errors = mutableMapOf<String, Throwable>()
            for (id in ids) albumRepository.deleteAlbum(id).onFailure { errors[id] = it }
            // An album can be gone although its request failed, when only the answer got lost.
            val remaining = if (errors.isEmpty()) emptySet() else existingAlbumIds() ?: errors.keys
            val failed = errors.filterKeys { it in remaining }
            val deleted = ids.toSet() - failed.keys
            _uiState.update {
                it.copy(
                    albums = it.albums.filterNot { album -> album.id in deleted },
                    selectedAlbumIds = it.selectedAlbumIds - deleted,
                    albumDeletion = if (failed.isEmpty()) null else AlbumDeletion(
                        failed = true,
                        missingPermission = failed.values.firstNotNullOfOrNull { error -> error.missingPermission() }
                    )
                )
            }
            // Photos that were only in a deleted album now count as "Not in an album".
            if (deleted.isNotEmpty()) refreshAlbums()
        }
    }

    private suspend fun existingAlbumIds(): Set<String>? =
        runCatchingCancellable { albumRepository.getAlbumsRaw().mapTo(HashSet()) { it.id } }.getOrNull()

    fun toggleProfilePopup(visible: Boolean) {
        _uiState.update { it.copy(showProfilePopup = visible) }
    }

    fun toggleStatsPopup(visible: Boolean) {
        _uiState.update { it.copy(showStatsPopup = visible) }
    }

    fun logout() = viewModelScope.launch {
        val currentUserId = _uiState.value.user?.id
        _uiState.update { it.copy(currentTab = HomeTab.HOME, showProfilePopup = false) }
        
         currentUserId?.let { accountRepository.deleteAccount(it) }
        
         sessionRepository.clearSession()
    }

    fun removeAccount(userId: String) = viewModelScope.launch {
        val currentUserId = _uiState.value.user?.id
        if (userId == currentUserId) {
            logout()
        } else {
            accountRepository.deleteAccount(userId)
        }
    }

    fun switchAccount(userId: String) = viewModelScope.launch {
        val account = accountRepository.getAccount(userId) ?: return@launch
        AppLogger.i("Home", "Switching to account ${account.userName} ($userId)")
        // This view model outlives the switch: left open, the popup would be back on returning to this account.
        _uiState.update { it.copy(showProfilePopup = false) }
        
         accountRepository.updateLastActive(userId)
        
         sessionRepository.saveSession(
            baseUrl = account.baseUrl,
            token = account.apiKey,
            userId = account.userId
        )
    }

    fun startAddAccount() {
        _uiState.update { it.copy(isLoggingInToAnotherAccount = true, showProfilePopup = false) }
    }

    fun cancelAddAccount() {
        _uiState.update { it.copy(isLoggingInToAnotherAccount = false) }
    }

    fun onSearchQueryChanged(query: String) = _uiState.update { it.copy(searchQuery = query) }
    
    fun toggleLayoutMode() {
        viewModelScope.launch {
            val newIsGrid = !_uiState.value.isGridView
            sessionRepository.saveDefaultLayoutGrid(newIsGrid)
        }
    }
    
    fun updateVirtualName(id: String, name: String) =
        _uiState.update { it.copy(virtualNames = it.virtualNames + (id to name)) }

    fun toggleCategory(status: AlbumStatus) {
        _uiState.update { state ->
            val newCollapsed = state.collapsedCategories.toMutableSet()
            if (newCollapsed.contains(status)) {
                newCollapsed.remove(status)
            } else {
                newCollapsed.add(status)
            }
            state.copy(collapsedCategories = newCollapsed)
        }
    }

    /** After an update, once there is a page to show it over. */
    private fun showUnseenNews() = viewModelScope.launch {
        if (!sessionRepository.hasUnseenNews.first()) return@launch
        _uiState.first { it.albums.isNotEmpty() || it.error != null }
        _uiState.update { it.copy(showWhatsNew = true, withPastNews = false) }
    }

    /** From the profile popup, which it replaces. */
    fun openWhatsNew() {
        _uiState.update { it.copy(showWhatsNew = true, withPastNews = true, showProfilePopup = false) }
    }

    fun closeWhatsNew() {
        _uiState.update { it.copy(showWhatsNew = false) }
        viewModelScope.launch { sessionRepository.markNewsSeen() }
    }

    fun dismissBackupWarning() {
        viewModelScope.launch {
            sessionRepository.saveBackupWarningShown(true)
        }
    }
}
