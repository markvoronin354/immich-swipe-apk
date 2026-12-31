package com.markvoronin.immichswipe.data.repository

import android.content.Context
import com.markvoronin.immichswipe.core.ActionButtonSize
import com.markvoronin.immichswipe.core.AppPalette
import com.markvoronin.immichswipe.core.AppStyle
import com.markvoronin.immichswipe.core.PaletteStyle
import com.markvoronin.immichswipe.core.AppTheme
import com.markvoronin.immichswipe.core.GlassBackground
import com.markvoronin.immichswipe.core.ButtonPositions
import com.markvoronin.immichswipe.core.ButtonStackOrientation
import com.markvoronin.immichswipe.core.ButtonStackStyle
import com.markvoronin.immichswipe.core.ButtonVisibility
import com.markvoronin.immichswipe.core.CornerButtonVisibility
import com.markvoronin.immichswipe.core.DoubleTapAction
import com.markvoronin.immichswipe.core.IconPosition
import com.markvoronin.immichswipe.core.ImmichOpenMode
import com.markvoronin.immichswipe.core.PlaybackBehavior
import com.markvoronin.immichswipe.core.ReminderInterval
import com.markvoronin.immichswipe.core.SessionConfig
import com.markvoronin.immichswipe.core.SortOrder
import com.markvoronin.immichswipe.core.SwipeAction
import com.markvoronin.immichswipe.core.SwipeBehavior
import com.markvoronin.immichswipe.core.SwipeSettings
import com.markvoronin.immichswipe.core.ToolbarButton
import com.markvoronin.immichswipe.core.net.CustomHeaders
import com.markvoronin.immichswipe.core.util.combine7
import com.markvoronin.immichswipe.core.WHATS_NEW_RELEASE
import com.markvoronin.immichswipe.data.datastore.SessionDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton


@Singleton
class SessionRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val accountRepository: AccountRepository
) : LoginSessionStore {

    private val dataStore = SessionDataStore(context)


    override val savedServerUrls: Flow<List<String>> = combine(
        dataStore.getSavedServerUrls(),
        accountRepository.allAccounts
    ) { dataStoreUrls, accounts ->
        val accountUrls = accounts.map { it.baseUrl }.toSet()
        (dataStoreUrls + accountUrls)
            .filter { it.isNotBlank() }
            .map { it.trim().removeSuffix("/") }
            .distinct()
            .sorted()
    }


    // One snapshot of URL, key and user id, emitted only when the session itself changes. Reading them as
    // separate flows re-emitted on every preference write and could pair one account's URL with another's key.
    override val sessionConfig: Flow<SessionConfig?> = dataStore.getSession().map { stored ->
        // The account row holds the custom headers. Read it here, right after the session changes, instead of
        // waiting for the accounts flow to catch up with a login that has just saved both.
        stored?.let {
            SessionConfig(
                baseUrl = it.baseUrl,
                apiKey = it.apiKey,
                userId = it.userId,
                headers = CustomHeaders.parse(accountRepository.getAccount(it.userId)?.customHeaders)
            )
        }
    }.distinctUntilChanged()


    val playbackBehavior: Flow<PlaybackBehavior> = dataStore.getAudioFocusMode().map { modeString ->
        if (modeString == null) return@map PlaybackBehavior.PAUSE_OTHERS
        try {
            PlaybackBehavior.valueOf(modeString)
        } catch (_: Exception) {
            PlaybackBehavior.PAUSE_OTHERS
        }
    }


    val themeMode: Flow<AppTheme> = dataStore.getThemeMode().map {
        it?.let { try { AppTheme.valueOf(it) } catch(_: Exception) { AppTheme.SYSTEM } } ?: AppTheme.SYSTEM
    }


    val appPalette: Flow<AppPalette> = dataStore.getAppPalette().map {
        try { AppPalette.valueOf(it) } catch (_: Exception) { AppPalette.OCEAN }
    }

    val customPaletteSeed: Flow<Int> = dataStore.getCustomPaletteSeed().map { it ?: AppPalette.DEFAULT_CUSTOM_SEED }

    val customPaletteStyle: Flow<PaletteStyle> = dataStore.getCustomPaletteStyle().map {
        it?.let { try { PaletteStyle.valueOf(it) } catch (_: Exception) { null } } ?: PaletteStyle.BALANCED
    }

    val appStyle: Flow<AppStyle> = dataStore.getAppStyle().map {
        it?.let { try { AppStyle.valueOf(it) } catch (_: Exception) { null } } ?: AppStyle.STANDARD
    }

    val glassBackground: Flow<GlassBackground> = dataStore.getGlassBackground().map {
        it?.let { try { GlassBackground.valueOf(it) } catch (_: Exception) { null } } ?: GlassBackground.GLOW
    }


    val fullscreenButtonPosition: Flow<IconPosition> = dataStore.getFullscreenIconPosition().map {
        it?.let { try { IconPosition.valueOf(it) } catch(_: Exception) { IconPosition.TOP_RIGHT } } ?: IconPosition.TOP_RIGHT
    }


    val immichButtonPosition: Flow<IconPosition> = dataStore.getImmichIconPosition().map {
        it?.let { try { IconPosition.valueOf(it) } catch(_: Exception) { IconPosition.BOTTOM_LEFT } } ?: IconPosition.BOTTOM_LEFT
    }

    val immichOpenMode: Flow<ImmichOpenMode> = dataStore.getImmichOpenMode().map {
        it?.let { try { ImmichOpenMode.valueOf(it) } catch(_: Exception) { ImmichOpenMode.APP } } ?: ImmichOpenMode.APP
    }

    val immichLongPressWeb: Flow<Boolean> = dataStore.getImmichLongPressWeb()


    val reminderEnabled: Flow<Boolean> = dataStore.isReminderEnabled()


    val reminderInterval: Flow<ReminderInterval> = dataStore.getReminderInterval().map {
        it?.let { try { ReminderInterval.valueOf(it) } catch(_: Exception) { ReminderInterval.OFTEN } } ?: ReminderInterval.OFTEN
    }

    val reminderCustomMinDays: Flow<Long> = dataStore.getReminderCustomMinDays()
    val reminderCustomMaxDays: Flow<Long> = dataStore.getReminderCustomMaxDays()


    val rotationButtonPosition: Flow<IconPosition> = dataStore.getCardDisplayIconPosition().map {
        it?.let { try { IconPosition.valueOf(it) } catch(_: Exception) { IconPosition.TOP_LEFT } } ?: IconPosition.TOP_LEFT
    }
    val cardDisplayButtonPosition: Flow<IconPosition> get() = rotationButtonPosition


    val muteButtonPosition: Flow<IconPosition> = dataStore.getMuteIconPosition().map {
        it?.let { try { IconPosition.valueOf(it) } catch(_: Exception) { IconPosition.BOTTOM_RIGHT } } ?: IconPosition.BOTTOM_RIGHT
    }


    val downloadButtonPosition: Flow<IconPosition> = dataStore.getDownloadIconPosition().map {
        it?.let { try { IconPosition.valueOf(it) } catch(_: Exception) { IconPosition.BOTTOM_LEFT } } ?: IconPosition.BOTTOM_LEFT
    }


    val shareButtonPosition: Flow<IconPosition> = dataStore.getShareIconPosition().map {
        it?.let { try { IconPosition.valueOf(it) } catch(_: Exception) { IconPosition.BOTTOM_RIGHT } } ?: IconPosition.BOTTOM_RIGHT
    }

    val infoButtonPosition: Flow<IconPosition> = dataStore.getInfoIconPosition().map {
        it?.let { try { IconPosition.valueOf(it) } catch(_: Exception) { IconPosition.BOTTOM_LEFT } } ?: IconPosition.BOTTOM_LEFT
    }

    val fullSizeButtonPosition: Flow<IconPosition> = dataStore.getFullSizeIconPosition().map {
        it?.let { try { IconPosition.valueOf(it) } catch(_: Exception) { IconPosition.BOTTOM_RIGHT } } ?: IconPosition.BOTTOM_RIGHT
    }

    val peopleButtonPosition: Flow<IconPosition> = dataStore.getPeopleIconPosition().map {
        it?.let { try { IconPosition.valueOf(it) } catch(_: Exception) { IconPosition.TOP_LEFT } } ?: IconPosition.TOP_LEFT
    }

    val buttonStackOrientation: Flow<ButtonStackOrientation> = dataStore.getButtonStackOrientation().map {
        it?.let { try { ButtonStackOrientation.valueOf(it) } catch(_: Exception) { ButtonStackOrientation.VERTICAL } } ?: ButtonStackOrientation.VERTICAL
    }

    val buttonStackStyle: Flow<ButtonStackStyle> = dataStore.getButtonStackStyle().map {
        it?.let { try { ButtonStackStyle.valueOf(it) } catch(_: Exception) { ButtonStackStyle.CONNECTED } } ?: ButtonStackStyle.CONNECTED
    }

    val buttonVisibility: Flow<CornerButtonVisibility> = dataStore.getButtonVisibility().map {
        it?.let { try { CornerButtonVisibility.valueOf(it) } catch(_: Exception) { CornerButtonVisibility.SHOWN } } ?: CornerButtonVisibility.SHOWN
    }

    val actionButtonSize: Flow<Int> = dataStore.getActionButtonSize().map {
        (it ?: ActionButtonSize.DEFAULT).coerceIn(ActionButtonSize.RANGE)
    }

    val showFullscreenButton: Flow<Boolean> = dataStore.isShowFullscreenIcon()
    val showImmichButton: Flow<Boolean> = dataStore.isShowImmichIcon()
    val showRotationButton: Flow<Boolean> = dataStore.isShowCardDisplayIcon()
    val showCardDisplayButton: Flow<Boolean> get() = showRotationButton
    val showMuteButton: Flow<Boolean> = dataStore.isShowMuteIcon()
    val showDownloadButton: Flow<Boolean> = dataStore.isShowDownloadIcon()
    val showShareButton: Flow<Boolean> = dataStore.isShowShareIcon()
    val showInfoButton: Flow<Boolean> = dataStore.isShowInfoIcon()
    val showFullSizeButton: Flow<Boolean> = dataStore.isShowFullSizeIcon()
    val showPeopleButton: Flow<Boolean> = dataStore.isShowPeopleIcon()
    val keepFullResolution: Flow<Boolean> = dataStore.isKeepFullResolution()


    val defaultLayoutGrid: Flow<Boolean> = dataStore.isDefaultLayoutGrid()

    val showFavoriteButton: Flow<Boolean> = dataStore.isShowFavorite()
    val autoNextOnFav: Flow<Boolean> = dataStore.isAutoNextOnFav()
    val includeArchived: Flow<Boolean> = dataStore.isIncludeArchived()

    /** Whether shared albums also show the photos of the other accounts saved in the app. */
    val sortOthersPhotos: Flow<Boolean> = dataStore.isSortOthersPhotos()
    val showSwipeButtons: Flow<Boolean> = dataStore.isShowSwipeButtons()
    val showArchiveButton: Flow<Boolean> = dataStore.isShowArchiveButton()
    val showLockButton: Flow<Boolean> = dataStore.isShowLockButton()
    val showAddToAlbumButton: Flow<Boolean> = dataStore.isShowAddToAlbumButton()
    val showToolbarLabels: Flow<Boolean> = dataStore.isShowToolbarLabels()
    val showTimeline: Flow<Boolean> = dataStore.isShowTimeline()
    val toolbarButtonOrder: Flow<List<ToolbarButton>> = dataStore.getToolbarButtonOrder().map { saved ->
        val parsed = saved.orEmpty().split(",").mapNotNull { name -> ToolbarButton.entries.find { it.name == name } }
        (parsed + ToolbarButton.entries).distinct()
    }
    /** Album ids the user last added assets to, most recent first. */
    val recentAlbumIds: Flow<List<String>> = dataStore.getRecentAlbumIds().map { saved ->
        saved.orEmpty().split(",").filter { it.isNotEmpty() }
    }

    /** Albums in which every photo belongs to someone else, so [userId] has nothing to sort there. */
    fun nothingToSortAlbumIds(userId: String): Flow<Set<String>> {
        val prefix = "$userId:"
        return dataStore.getNothingToSortAlbums().map { entries ->
            entries.filter { it.startsWith(prefix) }.mapTo(HashSet()) { it.removePrefix(prefix) }
        }
    }
    val backupWarningShown: Flow<Boolean> = dataStore.isBackupWarningShown()

    /** Whether the app was updated to a release with news that was not shown yet. */
    val hasUnseenNews: Flow<Boolean> = dataStore.getWhatsNewSeen().map { it != WHATS_NEW_RELEASE }
    val syncLocalDeletion: Flow<Boolean> = dataStore.isSyncLocalDeletion()
    val trashLocalDeletion: Flow<Boolean> = dataStore.isTrashLocalDeletion()
    val tapToSwipeEnabled: Flow<Boolean> = dataStore.isTapToSwipeEnabled()
    
    val doubleTapEnabled: Flow<Boolean> = dataStore.isDoubleTapEnabled()
    val doubleTapAction: Flow<DoubleTapAction> = dataStore.getDoubleTapAction().map {
        it?.let { try { DoubleTapAction.valueOf(it) } catch(_: Exception) { DoubleTapAction.FULLSCREEN } } ?: DoubleTapAction.FULLSCREEN
    }
    val swipeLeftAction: Flow<SwipeAction> = dataStore.getSwipeLeftAction().map { name ->
        SwipeAction.entries.find { it.name == name } ?: SwipeAction.DELETE
    }
    val swipeRightAction: Flow<SwipeAction> = dataStore.getSwipeRightAction().map { name ->
        SwipeAction.entries.find { it.name == name } ?: SwipeAction.KEEP
    }
    val swipeDownAction: Flow<SwipeAction> = dataStore.getSwipeDownAction().map { name ->
        SwipeAction.entries.find { it.name == name } ?: SwipeAction.UNDO
    }
    val swipeUpAction: Flow<SwipeAction> = dataStore.getSwipeUpAction().map { name ->
        SwipeAction.entries.find { it.name == name } ?: SwipeAction.DETAILS
    }
    val fullscreenSwipeDownUsesAction: Flow<Boolean> = dataStore.isFullscreenSwipeDownUsesAction()
    
    val sortOrder: Flow<SortOrder> = dataStore.getSortOrder().map {
        it?.let { try { SortOrder.valueOf(it) } catch(_: Exception) { SortOrder.CHRONOLOGICAL_DESC } } ?: SortOrder.CHRONOLOGICAL_DESC
    }


    override suspend fun saveSession(baseUrl: String, token: String, userId: String) {
        dataStore.saveSession(baseUrl, token, userId)
    }


    suspend fun savePlaybackBehavior(behavior: PlaybackBehavior) {
        dataStore.saveAudioFocusMode(behavior.name)
    }


    suspend fun saveThemeMode(theme: AppTheme) {
        dataStore.saveThemeMode(theme.name)
    }


    suspend fun saveAppPalette(palette: AppPalette) {
        dataStore.saveAppPalette(palette.name)
    }

    suspend fun saveCustomPaletteSeed(seed: Int) {
        dataStore.saveCustomPaletteSeed(seed)
    }

    suspend fun saveCustomPaletteStyle(style: PaletteStyle) {
        dataStore.saveCustomPaletteStyle(style.name)
    }

    suspend fun saveAppStyle(style: AppStyle) {
        dataStore.saveAppStyle(style.name)
    }

    suspend fun saveGlassBackground(background: GlassBackground) {
        dataStore.saveGlassBackground(background.name)
    }


    suspend fun saveFullscreenButtonPosition(pos: IconPosition) {
        dataStore.saveFullscreenIconPosition(pos.name)
    }


    suspend fun saveImmichButtonPosition(pos: IconPosition) {
        dataStore.saveImmichIconPosition(pos.name)
    }

    suspend fun saveImmichOpenMode(mode: ImmichOpenMode) {
        dataStore.saveImmichOpenMode(mode.name)
    }

    suspend fun saveImmichLongPressWeb(enabled: Boolean) {
        dataStore.saveImmichLongPressWeb(enabled)
    }

    suspend fun saveRotationButtonPosition(pos: IconPosition) {
        dataStore.saveCardDisplayIconPosition(pos.name)
    }


    suspend fun saveMuteButtonPosition(pos: IconPosition) {
        dataStore.saveMuteIconPosition(pos.name)
    }


    suspend fun saveDownloadButtonPosition(pos: IconPosition) {
        dataStore.saveDownloadIconPosition(pos.name)
    }


    suspend fun saveShareButtonPosition(pos: IconPosition) {
        dataStore.saveShareIconPosition(pos.name)
    }

    suspend fun saveInfoButtonPosition(pos: IconPosition) {
        dataStore.saveInfoIconPosition(pos.name)
    }

    suspend fun savePeopleButtonPosition(pos: IconPosition) {
        dataStore.savePeopleIconPosition(pos.name)
    }

    suspend fun saveFullSizeButtonPosition(pos: IconPosition) {
        dataStore.saveFullSizeIconPosition(pos.name)
    }

    suspend fun saveButtonStackOrientation(orientation: ButtonStackOrientation) {
        dataStore.saveButtonStackOrientation(orientation.name)
    }

    suspend fun saveButtonStackStyle(style: ButtonStackStyle) {
        dataStore.saveButtonStackStyle(style.name)
    }

    suspend fun saveButtonVisibility(visibility: CornerButtonVisibility) {
        dataStore.saveButtonVisibility(visibility.name)
    }

    suspend fun saveActionButtonSize(percent: Int) {
        dataStore.saveActionButtonSize(percent)
    }

    suspend fun resetActionButtons() { dataStore.resetActionButtons() }
    suspend fun resetInteractions() { dataStore.resetInteractions() }
    suspend fun resetSwipeActions() { dataStore.resetSwipeActions() }

    suspend fun saveShowFullscreenButton(show: Boolean) { dataStore.saveShowFullscreenIcon(show) }
    suspend fun saveShowImmichButton(show: Boolean) { dataStore.saveShowImmichIcon(show) }
    suspend fun saveShowRotationButton(show: Boolean) { dataStore.saveShowCardDisplayIcon(show) }
    suspend fun saveShowMuteButton(show: Boolean) { dataStore.saveShowMuteIcon(show) }
    suspend fun saveShowDownloadButton(show: Boolean) { dataStore.saveShowDownloadIcon(show) }
    suspend fun saveShowShareButton(show: Boolean) { dataStore.saveShowShareIcon(show) }
    suspend fun saveShowInfoButton(show: Boolean) { dataStore.saveShowInfoIcon(show) }
    suspend fun saveShowFullSizeButton(show: Boolean) { dataStore.saveShowFullSizeIcon(show) }
    suspend fun saveShowPeopleButton(show: Boolean) { dataStore.saveShowPeopleIcon(show) }
    suspend fun saveKeepFullResolution(keep: Boolean) { dataStore.saveKeepFullResolution(keep) }


    suspend fun saveDefaultLayoutGrid(isGrid: Boolean) {
        dataStore.saveDefaultLayoutGrid(isGrid)
    }

    suspend fun saveShowFavorite(show: Boolean) { dataStore.saveShowFavorite(show) }
    suspend fun saveAutoNextOnFav(autoNextOnFav: Boolean) { dataStore.saveAutoNextOnFav(autoNextOnFav) }
    suspend fun saveIncludeArchived(include: Boolean) { dataStore.saveIncludeArchived(include) }
    suspend fun saveSortOthersPhotos(sort: Boolean) { dataStore.saveSortOthersPhotos(sort) }
    suspend fun saveShowSwipeButtons(show: Boolean) { dataStore.saveShowSwipeButtons(show) }
    suspend fun saveShowArchiveButton(show: Boolean) { dataStore.saveShowArchiveButton(show) }
    suspend fun saveShowLockButton(show: Boolean) { dataStore.saveShowLockButton(show) }
    suspend fun saveShowAddToAlbumButton(show: Boolean) { dataStore.saveShowAddToAlbumButton(show) }
    suspend fun saveShowToolbarLabels(show: Boolean) { dataStore.saveShowToolbarLabels(show) }
    suspend fun saveShowTimeline(show: Boolean) { dataStore.saveShowTimeline(show) }
    suspend fun saveToolbarButtonOrder(order: List<ToolbarButton>) { dataStore.saveToolbarButtonOrder(order.joinToString(",") { it.name }) }
    suspend fun addRecentAlbumId(albumId: String) { dataStore.addRecentAlbumId(albumId) }
    suspend fun setNothingToSort(userId: String, albumId: String, nothingToSort: Boolean) {
        dataStore.setNothingToSortAlbum("$userId:$albumId", nothingToSort)
    }
    suspend fun saveBackupWarningShown(shown: Boolean) { dataStore.saveBackupWarningShown(shown) }
    suspend fun markNewsSeen() { dataStore.saveWhatsNewSeen(WHATS_NEW_RELEASE) }
    suspend fun saveSyncLocalDeletion(sync: Boolean) { dataStore.saveSyncLocalDeletion(sync) }
    suspend fun saveTapToSwipeEnabled(enabled: Boolean) { dataStore.saveTapToSwipeEnabled(enabled) }
    suspend fun saveDoubleTapEnabled(enabled: Boolean) { dataStore.saveDoubleTapEnabled(enabled) }
    suspend fun saveDoubleTapAction(action: DoubleTapAction) { dataStore.saveDoubleTapAction(action.name) }
    suspend fun saveSwipeActions(left: SwipeAction, right: SwipeAction) { dataStore.saveSwipeActions(left.name, right.name) }
    suspend fun saveSwipeDownAction(action: SwipeAction) { dataStore.saveSwipeDownAction(action.name) }
    suspend fun saveSwipeUpAction(action: SwipeAction) { dataStore.saveSwipeUpAction(action.name) }
    suspend fun saveFullscreenSwipeDownUsesAction(enabled: Boolean) { dataStore.saveFullscreenSwipeDownUsesAction(enabled) }
    suspend fun saveSortOrder(order: SortOrder) { dataStore.saveSortOrder(order.name) }

    suspend fun saveReminderEnabled(enabled: Boolean) { dataStore.saveReminderEnabled(enabled) }

    suspend fun saveReminderInterval(interval: ReminderInterval) { dataStore.saveReminderInterval(interval.name) }

    suspend fun saveReminderCustomMinDays(days: Long) { dataStore.saveReminderCustomMinDays(days) }

    suspend fun saveReminderCustomMaxDays(days: Long) { dataStore.saveReminderCustomMaxDays(days) }


    suspend fun clearSession() {
        dataStore.clearSession()
    }

    override suspend fun saveRecentServerUrl(url: String) {
        dataStore.saveRecentServerUrl(url)
    }

    override suspend fun removeSavedServerUrl(url: String) {
        dataStore.removeSavedServerUrl(url)
    }

    suspend fun migrateLegacySecrets() {
        dataStore.encryptStoredApiKeyIfNeeded()
        accountRepository.encryptLegacyApiKeys()
    }

    suspend fun initializeTutorialState() {
        dataStore.initializeTutorialStateForInstallOrUpgrade()
    }

    // Everything that came before the People button; swipeSettings adds the People button to it below.
    private val baseSwipeSettings: Flow<SwipeSettings> = combine(
        combine7(
            fullscreenButtonPosition, immichButtonPosition, cardDisplayButtonPosition,
            muteButtonPosition, downloadButtonPosition, shareButtonPosition, fullSizeButtonPosition
        ) { fullscreen, immich, rotation, mute, download, share, fullSize ->
            ButtonPositions(fullscreen, immich, rotation, mute, download, share, fullSize)
        },
        combine(
            combine7(
                showFullscreenButton, showImmichButton, showCardDisplayButton,
                showMuteButton, showDownloadButton, showShareButton, showFullSizeButton
            ) { fullscreen, immich, rotation, mute, download, share, fullSize ->
                listOf(fullscreen, immich, rotation, mute, download, share, fullSize)
            },
            showFavoriteButton, showLockButton, showArchiveButton, showSwipeButtons
        ) { first, favorite, lock, archive, swipeButtons ->
            ButtonVisibility(
                fullscreen = first[0], immich = first[1], rotation = first[2],
                mute = first[3], download = first[4], share = first[5], fullSize = first[6],
                favorite = favorite, lock = lock, archive = archive, swipeButtons = swipeButtons
            )
        },
        combine7(
            playbackBehavior, autoNextOnFav, syncLocalDeletion,
            trashLocalDeletion, sortOrder, tapToSwipeEnabled, keepFullResolution
        ) { playback, autoNext, sync, trash, order, tap, keepFullResolution ->
            SwipeBehavior(playback, autoNext, sync, trash, order, tap, keepFullResolution)
        }
    ) { positions, visibility, behavior ->
        SwipeSettings(positions, visibility, behavior)
    }.distinctUntilChanged()

    val swipeSettings: Flow<SwipeSettings> = combine(
        baseSwipeSettings, peopleButtonPosition, showPeopleButton
    ) { settings, peoplePosition, showPeople ->
        settings.copy(
            positions = settings.positions.copy(people = peoplePosition),
            visibility = settings.visibility.copy(people = showPeople)
        )
    }.distinctUntilChanged()

    val hasCompletedSwipeTutorial: Flow<Boolean> = dataStore.hasCompletedSwipeTutorial()
    suspend fun setHasCompletedSwipeTutorial(completed: Boolean) {
        dataStore.setHasCompletedSwipeTutorial(completed)
    }

    val hasCompletedDuplicatesTutorial: Flow<Boolean> = dataStore.hasCompletedDuplicatesTutorial()
    suspend fun setHasCompletedDuplicatesTutorial(completed: Boolean) {
        dataStore.setHasCompletedDuplicatesTutorial(completed)
    }

    val skipDeepAnalyzeConfirmation: Flow<Boolean> = dataStore.skipDeepAnalyzeConfirmation()
    suspend fun setSkipDeepAnalyzeConfirmation(skip: Boolean) {
        dataStore.setSkipDeepAnalyzeConfirmation(skip)
    }

    suspend fun resetTutorials() {
        dataStore.resetTutorials()
    }
}
