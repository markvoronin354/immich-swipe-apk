package com.markvoronin.immichswipe.feature.settings

import android.content.Context
import android.net.Uri
import androidx.annotation.VisibleForTesting
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.markvoronin.immichswipe.R
import com.markvoronin.immichswipe.core.AppLogger
import com.markvoronin.immichswipe.core.AppPalette
import com.markvoronin.immichswipe.core.AppStyle
import com.markvoronin.immichswipe.core.PaletteStyle
import com.markvoronin.immichswipe.core.AppTheme
import com.markvoronin.immichswipe.core.GlassBackground
import com.markvoronin.immichswipe.core.IconPosition
import com.markvoronin.immichswipe.core.ImmichOpenMode
import com.markvoronin.immichswipe.core.PlaybackBehavior
import com.markvoronin.immichswipe.core.ReminderInterval
import com.markvoronin.immichswipe.core.SessionManager
import com.markvoronin.immichswipe.core.SwipeAction
import com.markvoronin.immichswipe.core.ToolbarButton
import com.markvoronin.immichswipe.core.cache.CacheManager
import com.markvoronin.immichswipe.core.reminder.ReminderScheduler
import com.markvoronin.immichswipe.core.util.rethrowIfCancelled
import com.markvoronin.immichswipe.data.local.model.DatabaseExport
import com.markvoronin.immichswipe.data.repository.AccountRepository
import com.markvoronin.immichswipe.data.repository.BackgroundPhotoRepository
import com.markvoronin.immichswipe.data.repository.SessionRepository
import com.markvoronin.immichswipe.data.repository.SwipeDecisionRepository
import com.markvoronin.immichswipe.data.repository.UserRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val sessionRepository: SessionRepository,
    private val swipeDecisionRepository: SwipeDecisionRepository,
    private val userRepository: UserRepository,
    private val sessionManager: SessionManager,
    private val accountRepository: AccountRepository,
    private val reminderScheduler: ReminderScheduler,
    private val backgroundPhotoRepository: BackgroundPhotoRepository
) : ViewModel() {

    // Where backup files are read and written. Tests swap in their own dispatcher.
    @VisibleForTesting
    internal var ioDispatcher: CoroutineDispatcher = Dispatchers.IO

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        loadUserData()
        observeSettings()
    }

    private fun loadUserData() {
        viewModelScope.launch {
            try {
                val user = userRepository.getCurrentUser()
                _uiState.value = _uiState.value.copy(
                    userName = user.name ?: "",
                    userQuotaBytes = user.quotaUsageInBytes
                )
            } catch (e: Exception) {
                e.rethrowIfCancelled()
                AppLogger.e("SettingsVM", "Error loading user", e)
            }
        }
    }

    private fun observeSettings() {
        viewModelScope.launch {
            accountRepository.allAccounts.collect { accounts ->
                _uiState.update { it.copy(savedAccountsCount = accounts.size) }
            }
        }
        viewModelScope.launch {
            sessionRepository.playbackBehavior.collect { behavior ->
                _uiState.value = _uiState.value.copy(playbackBehavior = behavior)
            }
        }
        viewModelScope.launch {
            sessionRepository.themeMode.collect { theme ->
                _uiState.value = _uiState.value.copy(themeMode = theme)
            }
        }
        viewModelScope.launch {
            sessionRepository.appPalette.collect { palette ->
                _uiState.value = _uiState.value.copy(palette = palette)
            }
        }
        viewModelScope.launch {
            sessionRepository.customPaletteSeed.collect { seed ->
                _uiState.value = _uiState.value.copy(customPaletteSeed = seed)
            }
        }
        viewModelScope.launch {
            sessionRepository.customPaletteStyle.collect { style ->
                _uiState.value = _uiState.value.copy(customPaletteStyle = style)
            }
        }
        viewModelScope.launch {
            sessionRepository.appStyle.collect { style ->
                _uiState.value = _uiState.value.copy(appStyle = style)
            }
        }
        viewModelScope.launch {
            sessionRepository.glassBackground.collect { background ->
                _uiState.value = _uiState.value.copy(glassBackground = background)
            }
        }
        viewModelScope.launch {
            sessionRepository.fullscreenButtonPosition.collect { pos ->
                _uiState.value = _uiState.value.copy(fullscreenButtonPosition = pos)
            }
        }
        viewModelScope.launch {
            sessionRepository.immichButtonPosition.collect { pos ->
                _uiState.value = _uiState.value.copy(immichButtonPosition = pos)
            }
        }
        viewModelScope.launch {
            sessionRepository.immichOpenMode.collect { mode ->
                _uiState.value = _uiState.value.copy(immichOpenMode = mode)
            }
        }
        viewModelScope.launch {
            sessionRepository.immichLongPressWeb.collect { enabled ->
                _uiState.value = _uiState.value.copy(immichLongPressWeb = enabled)
            }
        }
        viewModelScope.launch {
            sessionRepository.rotationButtonPosition.collect { pos ->
                _uiState.value = _uiState.value.copy(rotationButtonPosition = pos)
            }
        }
        viewModelScope.launch {
            sessionRepository.muteButtonPosition.collect { pos ->
                _uiState.value = _uiState.value.copy(muteButtonPosition = pos)
            }
        }
        viewModelScope.launch {
            sessionRepository.downloadButtonPosition.collect { pos ->
                _uiState.value = _uiState.value.copy(downloadButtonPosition = pos)
            }
        }
        viewModelScope.launch {
            sessionRepository.shareButtonPosition.collect { pos ->
                _uiState.value = _uiState.value.copy(shareButtonPosition = pos)
            }
        }
        viewModelScope.launch {
            sessionRepository.infoButtonPosition.collect { pos ->
                _uiState.value = _uiState.value.copy(infoButtonPosition = pos)
            }
        }
        viewModelScope.launch {
            sessionRepository.peopleButtonPosition.collect { pos ->
                _uiState.value = _uiState.value.copy(peopleButtonPosition = pos)
            }
        }
        viewModelScope.launch {
            sessionRepository.fullSizeButtonPosition.collect { pos ->
                _uiState.value = _uiState.value.copy(fullSizeButtonPosition = pos)
            }
        }
        viewModelScope.launch {
            sessionRepository.buttonStackOrientation.collect { orientation ->
                _uiState.value = _uiState.value.copy(buttonStackOrientation = orientation)
            }
        }
        viewModelScope.launch {
            sessionRepository.buttonStackStyle.collect { style ->
                _uiState.value = _uiState.value.copy(buttonStackStyle = style)
            }
        }
        viewModelScope.launch {
            sessionRepository.buttonVisibility.collect { visibility ->
                _uiState.value = _uiState.value.copy(buttonVisibility = visibility)
            }
        }
        viewModelScope.launch {
            sessionRepository.actionButtonSize.collect { percent ->
                _uiState.value = _uiState.value.copy(actionButtonSize = percent)
            }
        }
        viewModelScope.launch {
            sessionRepository.showFullscreenButton.collect { show ->
                _uiState.value = _uiState.value.copy(showFullscreenButton = show)
            }
        }
        viewModelScope.launch {
            sessionRepository.showImmichButton.collect { show ->
                _uiState.value = _uiState.value.copy(showImmichButton = show)
            }
        }
        viewModelScope.launch {
            sessionRepository.showRotationButton.collect { show ->
                _uiState.value = _uiState.value.copy(showRotationButton = show)
            }
        }
        viewModelScope.launch {
            sessionRepository.showMuteButton.collect { show ->
                _uiState.value = _uiState.value.copy(showMuteButton = show)
            }
        }
        viewModelScope.launch {
            sessionRepository.showDownloadButton.collect { show ->
                _uiState.value = _uiState.value.copy(showDownloadButton = show)
            }
        }
        viewModelScope.launch {
            sessionRepository.showShareButton.collect { show ->
                _uiState.value = _uiState.value.copy(showShareButton = show)
            }
        }
        viewModelScope.launch {
            sessionRepository.showInfoButton.collect { show ->
                _uiState.value = _uiState.value.copy(showInfoButton = show)
            }
        }
        viewModelScope.launch {
            sessionRepository.showPeopleButton.collect { show ->
                _uiState.value = _uiState.value.copy(showPeopleButton = show)
            }
        }
        viewModelScope.launch {
            sessionRepository.showFullSizeButton.collect { show ->
                _uiState.value = _uiState.value.copy(showFullSizeButton = show)
            }
        }
        viewModelScope.launch {
            sessionRepository.keepFullResolution.collect { keep ->
                _uiState.value = _uiState.value.copy(keepFullResolution = keep)
            }
        }
        viewModelScope.launch {
            sessionRepository.showFavoriteButton.collect { show ->
                _uiState.value = _uiState.value.copy(showFavoriteButton = show)
            }
        }
        viewModelScope.launch {
            sessionRepository.autoNextOnFav.collect { autoNextOnFav ->
                _uiState.value = _uiState.value.copy(autoNextOnFav = autoNextOnFav)
            }
        }
        viewModelScope.launch {
            sessionRepository.includeArchived.collect { include ->
                _uiState.value = _uiState.value.copy(includeArchived = include)
            }
        }
        viewModelScope.launch {
            sessionRepository.sortOthersPhotos.collect { sort ->
                _uiState.value = _uiState.value.copy(sortOthersPhotos = sort)
            }
        }
        viewModelScope.launch {
            sessionRepository.sortOrder.collect { order ->
                _uiState.update { it.copy(sortOrder = order) }
            }
        }
        viewModelScope.launch {
            sessionRepository.showSwipeButtons.collect { show ->
                _uiState.update { it.copy(showSwipeButtons = show) }
            }
        }
        viewModelScope.launch {
            sessionRepository.showArchiveButton.collect { show ->
                _uiState.update { it.copy(showArchiveButton = show) }
            }
        }
        viewModelScope.launch {
            sessionRepository.showLockButton.collect { show ->
                _uiState.update { it.copy(showLockButton = show) }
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
            sessionRepository.toolbarButtonOrder.collect { order ->
                _uiState.update { it.copy(toolbarButtonOrder = order) }
            }
        }
        viewModelScope.launch {
            sessionRepository.syncLocalDeletion.collect { sync ->
                _uiState.update { it.copy(syncLocalDeletion = sync) }
            }
        }
        viewModelScope.launch {
            sessionRepository.trashLocalDeletion.collect { trash ->
                _uiState.update { it.copy(trashLocalDeletion = trash) }
            }
        }
        viewModelScope.launch {
            sessionRepository.tapToSwipeEnabled.collect { enabled ->
                _uiState.update { it.copy(tapToSwipeEnabled = enabled) }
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
            sessionRepository.swipeDownAction.collect { action ->
                _uiState.update { it.copy(swipeDownAction = action) }
            }
        }
        viewModelScope.launch {
            sessionRepository.fullscreenSwipeDownUsesAction.collect { usesAction ->
                _uiState.update { it.copy(fullscreenSwipeDownUsesAction = usesAction) }
            }
        }
        viewModelScope.launch {
            sessionRepository.reminderEnabled.collect { enabled ->
                _uiState.update { it.copy(reminderEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            sessionRepository.reminderInterval.collect { interval ->
                _uiState.update { it.copy(reminderInterval = interval) }
            }
        }
        viewModelScope.launch {
            sessionRepository.reminderCustomMinDays.collect { min ->
                _uiState.update { it.copy(reminderCustomMinDays = min) }
            }
        }
        viewModelScope.launch {
            sessionRepository.reminderCustomMaxDays.collect { max ->
                _uiState.update { it.copy(reminderCustomMaxDays = max) }
            }
        }
    }

    fun setPlaybackBehavior(behavior: PlaybackBehavior) {
        viewModelScope.launch {
            sessionRepository.savePlaybackBehavior(behavior)
        }
    }

    fun setThemeMode(theme: AppTheme) {
        viewModelScope.launch {
            sessionRepository.saveThemeMode(theme)
        }
    }

    fun setPalette(palette: AppPalette) {
        viewModelScope.launch {
            sessionRepository.saveAppPalette(palette)
        }
    }

    fun setAppStyle(style: AppStyle) {
        viewModelScope.launch {
            sessionRepository.saveAppStyle(style)
        }
    }

    fun setGlassBackground(background: GlassBackground) {
        viewModelScope.launch {
            sessionRepository.saveGlassBackground(background)
        }
    }

    /** Puts the photo at [uri] behind the glass. */
    fun setBackgroundPhoto(uri: Uri) {
        viewModelScope.launch {
            if (backgroundPhotoRepository.save(uri)) {
                sessionRepository.saveGlassBackground(GlassBackground.PHOTO)
            } else {
                _uiState.update { it.copy(hasBackgroundPhotoFailed = true) }
            }
        }
    }

    fun clearBackgroundPhotoFailure() = _uiState.update { it.copy(hasBackgroundPhotoFailed = false) }

    /** Saves the custom seed and style and switches to the custom palette. */
    fun applyCustomPalette(seed: Int, style: PaletteStyle) {
        viewModelScope.launch {
            sessionRepository.saveCustomPaletteSeed(seed)
            sessionRepository.saveCustomPaletteStyle(style)
            sessionRepository.saveAppPalette(AppPalette.CUSTOM)
        }
    }

    fun setFullscreenButtonPosition(pos: IconPosition) {
        viewModelScope.launch {
            sessionRepository.saveFullscreenButtonPosition(pos)
        }
    }

    fun setButtonStackOrientation(orientation: com.markvoronin.immichswipe.core.ButtonStackOrientation) {
        viewModelScope.launch {
            sessionRepository.saveButtonStackOrientation(orientation)
        }
    }

    fun setButtonVisibility(visibility: com.markvoronin.immichswipe.core.CornerButtonVisibility) {
        viewModelScope.launch {
            sessionRepository.saveButtonVisibility(visibility)
        }
    }

    fun setButtonStackStyle(style: com.markvoronin.immichswipe.core.ButtonStackStyle) {
        viewModelScope.launch {
            sessionRepository.saveButtonStackStyle(style)
        }
    }

    fun setActionButtonSize(percent: Int) {
        viewModelScope.launch {
            sessionRepository.saveActionButtonSize(percent)
        }
    }

    fun resetActionButtons() {
        viewModelScope.launch {
            sessionRepository.resetActionButtons()
        }
    }

    fun resetInteractions() {
        viewModelScope.launch {
            sessionRepository.resetInteractions()
        }
    }

    fun resetSwipeActions() {
        viewModelScope.launch {
            sessionRepository.resetSwipeActions()
        }
    }

    fun setImmichButtonPosition(pos: IconPosition) {
        viewModelScope.launch {
            sessionRepository.saveImmichButtonPosition(pos)
        }
    }

    fun setImmichOpenMode(mode: ImmichOpenMode) {
        viewModelScope.launch {
            sessionRepository.saveImmichOpenMode(mode)
        }
    }

    fun setRotationButtonPosition(pos: IconPosition) {
        viewModelScope.launch {
            sessionRepository.saveRotationButtonPosition(pos)
        }
    }

    fun setMuteButtonPosition(pos: IconPosition) {
        viewModelScope.launch {
            sessionRepository.saveMuteButtonPosition(pos)
        }
    }

    fun setDownloadButtonPosition(pos: IconPosition) {
        viewModelScope.launch {
            sessionRepository.saveDownloadButtonPosition(pos)
        }
    }

    fun setShareButtonPosition(pos: IconPosition) {
        viewModelScope.launch {
            sessionRepository.saveShareButtonPosition(pos)
        }
    }

    fun setInfoButtonPosition(pos: IconPosition) {
        viewModelScope.launch {
            sessionRepository.saveInfoButtonPosition(pos)
        }
    }

    fun setPeopleButtonPosition(pos: IconPosition) {
        viewModelScope.launch {
            sessionRepository.savePeopleButtonPosition(pos)
        }
    }

    fun setFullSizeButtonPosition(pos: IconPosition) {
        viewModelScope.launch {
            sessionRepository.saveFullSizeButtonPosition(pos)
        }
    }

    fun setShowFullscreenButton(show: Boolean) {
        viewModelScope.launch { sessionRepository.saveShowFullscreenButton(show) }
    }

    fun setShowImmichButton(show: Boolean) {
        viewModelScope.launch { sessionRepository.saveShowImmichButton(show) }
    }

    fun setShowRotationButton(show: Boolean) {
        viewModelScope.launch { sessionRepository.saveShowRotationButton(show) }
    }

    fun setShowMuteButton(show: Boolean) {
        viewModelScope.launch { sessionRepository.saveShowMuteButton(show) }
    }

    fun setShowDownloadButton(show: Boolean) {
        viewModelScope.launch { sessionRepository.saveShowDownloadButton(show) }
    }

    fun setShowShareButton(show: Boolean) {
        viewModelScope.launch { sessionRepository.saveShowShareButton(show) }
    }

    fun setShowInfoButton(show: Boolean) {
        viewModelScope.launch { sessionRepository.saveShowInfoButton(show) }
    }

    fun setShowPeopleButton(show: Boolean) {
        viewModelScope.launch { sessionRepository.saveShowPeopleButton(show) }
    }

    fun setShowFullSizeButton(show: Boolean) {
        viewModelScope.launch { sessionRepository.saveShowFullSizeButton(show) }
    }

    fun setKeepFullResolution(keep: Boolean) {
        viewModelScope.launch { sessionRepository.saveKeepFullResolution(keep) }
    }

    fun setShowFavorite(show: Boolean) {
        viewModelScope.launch { sessionRepository.saveShowFavorite(show) }
    }

    fun setAutoNextOnFav(autoNextOnFav: Boolean) {
        viewModelScope.launch { sessionRepository.saveAutoNextOnFav(autoNextOnFav) }
    }

    fun setShowSwipeButtons(show: Boolean) {
        viewModelScope.launch {
            sessionRepository.saveShowSwipeButtons(show)
        }
    }

    fun setShowArchiveButton(show: Boolean) {
        viewModelScope.launch {
            sessionRepository.saveShowArchiveButton(show)
        }
    }

    fun setShowLockButton(show: Boolean) {
        viewModelScope.launch {
            sessionRepository.saveShowLockButton(show)
        }
    }

    fun setShowAddToAlbumButton(show: Boolean) {
        viewModelScope.launch {
            sessionRepository.saveShowAddToAlbumButton(show)
        }
    }

    fun setShowToolbarLabels(show: Boolean) {
        viewModelScope.launch {
            sessionRepository.saveShowToolbarLabels(show)
        }
    }

    fun setToolbarButtonOrder(order: List<ToolbarButton>) {
        _uiState.update { it.copy(toolbarButtonOrder = order) }
        viewModelScope.launch {
            sessionRepository.saveToolbarButtonOrder(order)
        }
    }

    fun setSortOthersPhotos(sort: Boolean) {
        viewModelScope.launch { sessionRepository.saveSortOthersPhotos(sort) }
    }

    fun setIncludeArchived(include: Boolean) {
        viewModelScope.launch { sessionRepository.saveIncludeArchived(include) }
    }

    fun setSyncLocalDeletion(sync: Boolean) {
        viewModelScope.launch {
            sessionRepository.saveSyncLocalDeletion(sync)
        }
    }


    fun setTapToSwipeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            sessionRepository.saveTapToSwipeEnabled(enabled)
        }
    }

    fun setDoubleTapEnabled(enabled: Boolean) {
        viewModelScope.launch {
            sessionRepository.saveDoubleTapEnabled(enabled)
        }
    }

    fun setDoubleTapAction(action: com.markvoronin.immichswipe.core.DoubleTapAction) {
        viewModelScope.launch {
            sessionRepository.saveDoubleTapAction(action)
        }
    }

    // The two sides can't share an action, so picking the other side's action hands it this side's old one.
    fun setSwipeLeftAction(action: SwipeAction) {
        val state = _uiState.value
        saveSwipeActions(action, if (action == state.swipeRightAction) state.swipeLeftAction else state.swipeRightAction)
    }

    fun setSwipeRightAction(action: SwipeAction) {
        val state = _uiState.value
        saveSwipeActions(if (action == state.swipeLeftAction) state.swipeRightAction else state.swipeLeftAction, action)
    }

    // Swipe down has no toolbar button or tap zone to tell apart from, so it may repeat a side's action.
    fun setSwipeDownAction(action: SwipeAction) {
        viewModelScope.launch {
            sessionRepository.saveSwipeDownAction(action)
        }
    }

    // Swipe up is the only way into the details panel, so moving it off Details turns on the Info button.
    fun setSwipeUpAction(action: SwipeAction) {
        viewModelScope.launch {
            sessionRepository.saveSwipeUpAction(action)
            if (action != SwipeAction.DETAILS && !_uiState.value.showInfoButton) {
                sessionRepository.saveShowInfoButton(true)
            }
        }
    }

    fun setFullscreenSwipeDownUsesAction(enabled: Boolean) {
        viewModelScope.launch {
            sessionRepository.saveFullscreenSwipeDownUsesAction(enabled)
        }
    }

    private fun saveSwipeActions(left: SwipeAction, right: SwipeAction) {
        viewModelScope.launch {
            sessionRepository.saveSwipeActions(left, right)
        }
    }

    fun resetTutorials() {
        viewModelScope.launch {
            sessionRepository.resetTutorials()
        }
    }

    fun setReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            sessionRepository.saveReminderEnabled(enabled)
            if (enabled) {
                reminderScheduler.schedule(
                    _uiState.value.reminderInterval,
                    customMinDays = _uiState.value.reminderCustomMinDays,
                    customMaxDays = _uiState.value.reminderCustomMaxDays
                )
            } else {
                reminderScheduler.cancel()
            }
        }
    }

    fun setReminderInterval(interval: ReminderInterval) {
        viewModelScope.launch {
            sessionRepository.saveReminderInterval(interval)
            if (_uiState.value.reminderEnabled) {
                reminderScheduler.schedule(
                    interval,
                    customMinDays = _uiState.value.reminderCustomMinDays,
                    customMaxDays = _uiState.value.reminderCustomMaxDays
                )
            }
        }
    }

    fun setCustomReminderRange(minDays: Long, maxDays: Long) {
        viewModelScope.launch {
            val validMin = minDays.coerceAtLeast(1L)
            val validMax = maxDays.coerceAtLeast(validMin)
            sessionRepository.saveReminderCustomMinDays(validMin)
            sessionRepository.saveReminderCustomMaxDays(validMax)
            if (_uiState.value.reminderEnabled && _uiState.value.reminderInterval == ReminderInterval.CUSTOM) {
                reminderScheduler.schedule(
                    ReminderInterval.CUSTOM,
                    customMinDays = validMin,
                    customMaxDays = validMax
                )
            }
        }
    }

    fun setShowCustomReminderDialog(show: Boolean) {
        _uiState.update { it.copy(showCustomReminderDialog = show) }
    }

    fun logout() {
        viewModelScope.launch {
            reminderScheduler.cancel()
            sessionRepository.clearSession()
        }
    }

    fun removeAllAccounts() {
        viewModelScope.launch {
            reminderScheduler.cancel()
            accountRepository.deleteAllAccounts()
            sessionRepository.clearSession()
        }
    }



    fun requestDatabaseAction(action: DatabaseAction, scope: DatabaseScope) {
        _uiState.value = _uiState.value.copy(
            pendingDatabaseAction = action,
            pendingDatabaseScope = scope
        )
    }

    fun dismissDatabaseConfirmation() {
        _uiState.value = _uiState.value.copy(
            pendingDatabaseAction = null,
            pendingDatabaseScope = null
        )
    }

    fun executeDelete(scope: DatabaseScope, context: Context) {
        viewModelScope.launch {
            val userId = sessionManager.getUserId()
            if (scope == DatabaseScope.ALL) {
                swipeDecisionRepository.clearAllData()
            } else {
                userId?.let { swipeDecisionRepository.clearUserData(it) }
            }
            dismissDatabaseConfirmation()
            _uiState.value = _uiState.value.copy(
                databaseActionStatus = context.getString(R.string.settings_db_delete_success)
            )
        }
    }

    fun exportDatabase(scope: DatabaseScope, outputStream: OutputStream, context: Context) {
        viewModelScope.launch {
            try {
                val userId = sessionManager.getUserId()
                val rawDecisions = if (scope == DatabaseScope.ALL) {
                    swipeDecisionRepository.getAllDecisionsRaw()
                } else {
                    userId?.let { swipeDecisionRepository.getAllDecisionsForUserRaw(it) } ?: emptyList()
                }
                val decisions = rawDecisions.filter { !it.decision.equals("SKIP", ignoreCase = true) }
                val history = if (scope == DatabaseScope.ALL) {
                    swipeDecisionRepository.getAllSyncHistoryRaw()
                } else {
                    userId?.let { swipeDecisionRepository.getAllSyncHistoryForUserRaw(it) } ?: emptyList()
                }

                val export = DatabaseExport(
                    swipeDecisions = decisions,
                    syncHistory = history,
                    scope = scope.name,
                    userId = if (scope == DatabaseScope.USER) userId else null
                )

                // A big history makes both the JSON and the file write slow: not on the main thread.
                withContext(ioDispatcher) {
                    val json = com.google.gson.Gson().toJson(export)
                    outputStream.use { it.write(json.toByteArray()) }
                }

                _uiState.value = _uiState.value.copy(
                    databaseActionStatus = context.resources.getQuantityString(R.plurals.settings_db_export_success, decisions.size, decisions.size)
                )
            } catch (e: Exception) {
                e.rethrowIfCancelled()
                _uiState.value = _uiState.value.copy(
                    databaseActionStatus = context.getString(R.string.settings_db_export_error, e.message ?: "")
                )
            } finally {
                dismissDatabaseConfirmation()
            }
        }
    }

    fun importDatabase(inputStream: InputStream, context: Context) {
        viewModelScope.launch {
            try {
                val export = withContext(ioDispatcher) {
                    val json = inputStream.bufferedReader().use { it.readText() }
                    com.google.gson.Gson().fromJson(json, DatabaseExport::class.java)
                }

                val rawDecisions = export?.swipeDecisions ?: emptyList()
                val rawHistory = export?.syncHistory ?: emptyList()

                val nonSkipDecisions = rawDecisions.filter { !it.decision.equals("SKIP", ignoreCase = true) }
                val cleanedHistory = rawHistory.map { it.copy(skippedCount = 0) }

                swipeDecisionRepository.importData(rawDecisions, cleanedHistory)

                _uiState.value = _uiState.value.copy(
                    databaseActionStatus = context.resources.getQuantityString(
                        R.plurals.settings_db_import_success,
                        nonSkipDecisions.size,
                        nonSkipDecisions.size
                    )
                )
            } catch (e: Exception) {
                e.rethrowIfCancelled()
                _uiState.value = _uiState.value.copy(
                    databaseActionStatus = context.getString(R.string.settings_db_import_error, e.message ?: "")
                )
            } finally {
                dismissDatabaseConfirmation()
            }
        }
    }

    fun clearDatabaseActionStatus() {
        _uiState.value = _uiState.value.copy(databaseActionStatus = null)
    }

    fun setShowLogs(show: Boolean) {
        _uiState.value = _uiState.value.copy(showLogsDialog = show)
    }

    fun setShowActionButtonsDialog(show: Boolean) {
        _uiState.value = _uiState.value.copy(showActionButtonsDialog = show)
    }

    fun setShowInteractionsDialog(show: Boolean) {
        _uiState.value = _uiState.value.copy(showInteractionsDialog = show)
    }

    fun setShowSwipeActionsDialog(show: Boolean) {
        _uiState.value = _uiState.value.copy(showSwipeActionsDialog = show)
    }

    fun setShowCustomPaletteEditor(show: Boolean) {
        _uiState.value = _uiState.value.copy(showCustomPaletteEditor = show)
    }

    fun setShowClearCacheConfirmation(show: Boolean) {
        _uiState.value = _uiState.value.copy(showClearCacheConfirmation = show)
    }

    fun clearLogs() {
        AppLogger.clearLogs()
    }

    fun getLogs(): String {
        return AppLogger.getLogs()
    }

    fun clearAppCache(context: Context) {
        viewModelScope.launch {
            try {
                CacheManager.clearAllCache(context)
                val successMessage = context.getString(R.string.settings_clear_cache_success)
                _uiState.value = _uiState.value.copy(
                    databaseActionStatus = successMessage,
                    showClearCacheConfirmation = false
                )
            } catch (e: Exception) {
                e.rethrowIfCancelled()
                AppLogger.e("SettingsVM", "Failed to clear cache", e)
                _uiState.value = _uiState.value.copy(
                    databaseActionStatus = context.getString(R.string.settings_clear_cache_error, e.message.orEmpty()),
                    showClearCacheConfirmation = false
                )
            }
        }
    }
}
