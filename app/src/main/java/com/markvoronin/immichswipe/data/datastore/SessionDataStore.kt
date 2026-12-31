package com.markvoronin.immichswipe.data.datastore

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.markvoronin.immichswipe.core.SecretStore
import com.markvoronin.immichswipe.core.whatsNewSeenAtStart
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map


val Context.dataStore by preferencesDataStore(name = "session")

class SessionDataStore(private val context: Context) {

    companion object {
        private val KEY_BASE_URL = stringPreferencesKey("base_url")
        private val KEY_API_KEY = stringPreferencesKey("api_key")
        private val KEY_USER_ID = stringPreferencesKey("user_id")
        private val KEY_SAVED_SERVER_URLS = stringSetPreferencesKey("saved_server_urls")
        private val KEY_AUDIO_FOCUS = stringPreferencesKey("audio_focus")
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        private val KEY_APP_PALETTE = stringPreferencesKey("app_palette")
        private val KEY_CUSTOM_PALETTE_SEED = intPreferencesKey("custom_palette_seed")
        private val KEY_CUSTOM_PALETTE_STYLE = stringPreferencesKey("custom_palette_style")
        private val KEY_APP_STYLE = stringPreferencesKey("app_style")
        private val KEY_GLASS_BACKGROUND = stringPreferencesKey("glass_background")
        private val KEY_FULLSCREEN_ICON_POS = stringPreferencesKey("fullscreen_icon_pos")
        private val KEY_IMMICH_ICON_POS = stringPreferencesKey("immich_icon_pos")
        private val KEY_IMMICH_OPEN_MODE = stringPreferencesKey("immich_open_mode")
        private val KEY_IMMICH_LONG_PRESS_WEB = booleanPreferencesKey("immich_long_press_web")
        private val KEY_CARD_DISPLAY_ICON_POS = stringPreferencesKey("card_display_icon_pos")
        private val KEY_MUTE_ICON_POS = stringPreferencesKey("mute_icon_pos")
        private val KEY_DOWNLOAD_ICON_POS = stringPreferencesKey("download_icon_pos")
        private val KEY_SHARE_ICON_POS = stringPreferencesKey("share_icon_pos")
        private val KEY_INFO_ICON_POS = stringPreferencesKey("info_icon_pos")
        private val KEY_FULL_SIZE_ICON_POS = stringPreferencesKey("full_size_icon_pos")
        private val KEY_PEOPLE_ICON_POS = stringPreferencesKey("people_icon_pos")
        private val KEY_BUTTON_STACK_ORIENTATION = stringPreferencesKey("button_stack_orientation")
        private val KEY_BUTTON_STACK_STYLE = stringPreferencesKey("button_stack_style")
        private val KEY_BUTTON_VISIBILITY = stringPreferencesKey("button_visibility")
        private val KEY_ACTION_BUTTON_SIZE = intPreferencesKey("action_button_size")
        private val KEY_SHOW_FULLSCREEN_ICON = booleanPreferencesKey("show_fullscreen_icon")
        private val KEY_SHOW_IMMICH_ICON = booleanPreferencesKey("show_immich_icon")
        private val KEY_SHOW_CARD_DISPLAY_ICON = booleanPreferencesKey("show_card_display_icon")
        private val KEY_SHOW_MUTE_ICON = booleanPreferencesKey("show_mute_icon")
        private val KEY_SHOW_DOWNLOAD_ICON = booleanPreferencesKey("show_download_icon")
        private val KEY_SHOW_SHARE_ICON = booleanPreferencesKey("show_share_icon")
        private val KEY_SHOW_INFO_ICON = booleanPreferencesKey("show_info_icon")
        private val KEY_SHOW_FULL_SIZE_ICON = booleanPreferencesKey("show_full_size_icon")
        private val KEY_SHOW_PEOPLE_ICON = booleanPreferencesKey("show_people_icon")
        private val KEY_KEEP_FULL_RESOLUTION = booleanPreferencesKey("keep_full_resolution")
        private val KEY_DEFAULT_LAYOUT_GRID = booleanPreferencesKey("default_layout_grid")
        private val KEY_SHOW_FAVORITE = booleanPreferencesKey("show_favorite")
        private val KEY_AUTO_NEXT_ON_FAV = booleanPreferencesKey("auto_next_on_fav")
        private val KEY_INCLUDE_ARCHIVED = booleanPreferencesKey("include_archived")
        private val KEY_SORT_OTHERS_PHOTOS = booleanPreferencesKey("sort_others_photos")
        private val KEY_SORT_ORDER = stringPreferencesKey("sort_order")
        private val KEY_SHOW_SWIPE_BUTTONS = booleanPreferencesKey("show_swipe_buttons")
        private val KEY_SHOW_ARCHIVE = booleanPreferencesKey("show_archive")
        private val KEY_SHOW_LOCK = booleanPreferencesKey("show_lock")
        private val KEY_SHOW_ADD_TO_ALBUM = booleanPreferencesKey("show_add_to_album")
        private val KEY_SHOW_TOOLBAR_LABELS = booleanPreferencesKey("show_toolbar_labels")
        private val KEY_SHOW_TIMELINE = booleanPreferencesKey("show_timeline")
        private val KEY_TOOLBAR_BUTTON_ORDER = stringPreferencesKey("toolbar_button_order")
        private val KEY_RECENT_ALBUM_IDS = stringPreferencesKey("recent_album_ids")
        private const val MAX_RECENT_ALBUMS = 50
        private val KEY_NOTHING_TO_SORT_ALBUMS = stringSetPreferencesKey("nothing_to_sort_albums")
        private val KEY_BACKUP_WARNING_SHOWN = booleanPreferencesKey("backup_warning_shown")
        private val KEY_SYNC_LOCAL_DELETION = booleanPreferencesKey("sync_local_deletion")
        private val KEY_TRASH_LOCAL_DELETION = booleanPreferencesKey("trash_local_deletion")
        private val KEY_TAP_TO_SWIPE = booleanPreferencesKey("tap_to_swipe")
        private val KEY_DOUBLE_TAP_ENABLED = booleanPreferencesKey("double_tap_enabled")
        private val KEY_DOUBLE_TAP_ACTION = stringPreferencesKey("double_tap_action")
        private val KEY_SWIPE_LEFT_ACTION = stringPreferencesKey("swipe_left_action")
        private val KEY_SWIPE_RIGHT_ACTION = stringPreferencesKey("swipe_right_action")
        private val KEY_SWIPE_DOWN_ACTION = stringPreferencesKey("swipe_down_action")
        private val KEY_SWIPE_UP_ACTION = stringPreferencesKey("swipe_up_action")
        private val KEY_FULLSCREEN_SWIPE_DOWN_USES_ACTION = booleanPreferencesKey("fullscreen_swipe_down_uses_action")
        private val KEY_REMINDER_ENABLED = booleanPreferencesKey("reminder_enabled")
        private val KEY_REMINDER_INTERVAL = stringPreferencesKey("reminder_interval")
        private val KEY_REMINDER_CUSTOM_MIN_DAYS = androidx.datastore.preferences.core.longPreferencesKey("reminder_custom_min_days")
        private val KEY_REMINDER_CUSTOM_MAX_DAYS = androidx.datastore.preferences.core.longPreferencesKey("reminder_custom_max_days")
        private val KEY_INITIAL_INSTALL_PROCESSED = booleanPreferencesKey("initial_install_processed")
        private val KEY_HAS_COMPLETED_SWIPE_TUTORIAL = booleanPreferencesKey("has_completed_swipe_tutorial")
        private val KEY_HAS_COMPLETED_DUPLICATES_TUTORIAL = booleanPreferencesKey("has_completed_duplicates_tutorial")
        private val KEY_WHATS_NEW_SEEN = stringPreferencesKey("whats_new_seen")
        private val KEY_SKIP_DEEP_ANALYZE_CONFIRMATION = booleanPreferencesKey("skip_deep_analyze_confirmation")
    }

    suspend fun saveSession(baseUrl: String, apiKey: String, userId: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_BASE_URL] = baseUrl
            prefs[KEY_API_KEY] = SecretStore.default.encrypt(apiKey)
            prefs[KEY_USER_ID] = userId
        }
    }

    /**
     * URL, API key and user id read from one snapshot, so they always belong to the same account.
     * Emits only when one of them changes, not on every preference write; null when any is missing.
     */
    fun getSession(): Flow<StoredSession?> = context.dataStore.data
        .map { prefs ->
            val url = prefs[KEY_BASE_URL]
            val key = prefs[KEY_API_KEY]
            val userId = prefs[KEY_USER_ID]
            if (url != null && key != null && userId != null) Triple(url, key, userId) else null
        }
        .distinctUntilChanged()
        // Decrypt only after the filter, so unrelated writes never touch the Keystore.
        .map { stored ->
            stored?.let { (url, encryptedKey, userId) ->
                SecretStore.default.decrypt(encryptedKey)?.let { StoredSession(url, it, userId) }
            }
        }

    data class StoredSession(val baseUrl: String, val apiKey: String, val userId: String)

    suspend fun encryptStoredApiKeyIfNeeded() {
        context.dataStore.edit { prefs ->
            val stored = prefs[KEY_API_KEY] ?: return@edit
            if (SecretStore.default.needsEncryption(stored)) {
                prefs[KEY_API_KEY] = SecretStore.default.encrypt(stored)
            }
        }
    }

    fun getSavedServerUrls(): Flow<Set<String>> {
        return context.dataStore.data.map { it[KEY_SAVED_SERVER_URLS] ?: emptySet() }
    }

    suspend fun saveRecentServerUrl(url: String) {
        if (url.isBlank()) return
        val cleanUrl = url.trim().removeSuffix("/")
        context.dataStore.edit { prefs ->
            val current = prefs[KEY_SAVED_SERVER_URLS] ?: emptySet()
            prefs[KEY_SAVED_SERVER_URLS] = current + cleanUrl
        }
    }

    suspend fun removeSavedServerUrl(url: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[KEY_SAVED_SERVER_URLS] ?: emptySet()
            prefs[KEY_SAVED_SERVER_URLS] = current - url
        }
    }

    fun getAudioFocusMode(): Flow<String?> {
        return context.dataStore.data.map { it[KEY_AUDIO_FOCUS] }
    }

    suspend fun saveAudioFocusMode(mode: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_AUDIO_FOCUS] = mode
        }
    }

    fun getThemeMode(): Flow<String?> = context.dataStore.data.map { it[KEY_THEME_MODE] }
    
    suspend fun saveThemeMode(mode: String) {
        context.dataStore.edit { it[KEY_THEME_MODE] = mode }
    }

    fun getAppPalette(): Flow<String> = context.dataStore.data.map {
        it[KEY_APP_PALETTE] ?: if (it[KEY_DYNAMIC_COLOR] == false) "OCEAN" else "WALLPAPER"
    }

    suspend fun saveAppPalette(palette: String) {
        context.dataStore.edit { it[KEY_APP_PALETTE] = palette }
    }

    fun getCustomPaletteSeed(): Flow<Int?> = context.dataStore.data.map { it[KEY_CUSTOM_PALETTE_SEED] }

    suspend fun saveCustomPaletteSeed(seed: Int) {
        context.dataStore.edit { it[KEY_CUSTOM_PALETTE_SEED] = seed }
    }

    fun getCustomPaletteStyle(): Flow<String?> = context.dataStore.data.map { it[KEY_CUSTOM_PALETTE_STYLE] }

    suspend fun saveCustomPaletteStyle(style: String) {
        context.dataStore.edit { it[KEY_CUSTOM_PALETTE_STYLE] = style }
    }

    fun getAppStyle(): Flow<String?> = context.dataStore.data.map { it[KEY_APP_STYLE] }

    suspend fun saveAppStyle(style: String) {
        context.dataStore.edit { it[KEY_APP_STYLE] = style }
    }

    fun getGlassBackground(): Flow<String?> = context.dataStore.data.map { it[KEY_GLASS_BACKGROUND] }

    suspend fun saveGlassBackground(background: String) {
        context.dataStore.edit { it[KEY_GLASS_BACKGROUND] = background }
    }

    fun getFullscreenIconPosition(): Flow<String?> = context.dataStore.data.map { it[KEY_FULLSCREEN_ICON_POS] }
    
    suspend fun saveFullscreenIconPosition(pos: String) {
        context.dataStore.edit { it[KEY_FULLSCREEN_ICON_POS] = pos }
    }

    fun getImmichIconPosition(): Flow<String?> = context.dataStore.data.map { it[KEY_IMMICH_ICON_POS] }

    suspend fun saveImmichIconPosition(pos: String) {
        context.dataStore.edit { it[KEY_IMMICH_ICON_POS] = pos }
    }

    fun getImmichOpenMode(): Flow<String?> = context.dataStore.data.map { it[KEY_IMMICH_OPEN_MODE] }

    suspend fun saveImmichOpenMode(mode: String) {
        context.dataStore.edit { it[KEY_IMMICH_OPEN_MODE] = mode }
    }

    fun getImmichLongPressWeb(): Flow<Boolean> = context.dataStore.data.map { it[KEY_IMMICH_LONG_PRESS_WEB] ?: true }

    suspend fun saveImmichLongPressWeb(enabled: Boolean) {
        context.dataStore.edit { it[KEY_IMMICH_LONG_PRESS_WEB] = enabled }
    }

    fun getCardDisplayIconPosition(): Flow<String?> = context.dataStore.data.map { it[KEY_CARD_DISPLAY_ICON_POS] }

    suspend fun saveCardDisplayIconPosition(pos: String) {
        context.dataStore.edit { it[KEY_CARD_DISPLAY_ICON_POS] = pos }
    }

    fun getMuteIconPosition(): Flow<String?> = context.dataStore.data.map { it[KEY_MUTE_ICON_POS] }

    suspend fun saveMuteIconPosition(pos: String) {
        context.dataStore.edit { it[KEY_MUTE_ICON_POS] = pos }
    }

    fun getDownloadIconPosition(): Flow<String?> = context.dataStore.data.map { it[KEY_DOWNLOAD_ICON_POS] }

    suspend fun saveDownloadIconPosition(pos: String) {
        context.dataStore.edit { it[KEY_DOWNLOAD_ICON_POS] = pos }
    }

    fun getShareIconPosition(): Flow<String?> = context.dataStore.data.map { it[KEY_SHARE_ICON_POS] }

    suspend fun saveShareIconPosition(pos: String) {
        context.dataStore.edit { it[KEY_SHARE_ICON_POS] = pos }
    }

    fun getInfoIconPosition(): Flow<String?> = context.dataStore.data.map { it[KEY_INFO_ICON_POS] }

    suspend fun saveInfoIconPosition(pos: String) {
        context.dataStore.edit { it[KEY_INFO_ICON_POS] = pos }
    }

    fun getPeopleIconPosition(): Flow<String?> = context.dataStore.data.map { it[KEY_PEOPLE_ICON_POS] }

    suspend fun savePeopleIconPosition(pos: String) {
        context.dataStore.edit { it[KEY_PEOPLE_ICON_POS] = pos }
    }

    fun getFullSizeIconPosition(): Flow<String?> = context.dataStore.data.map { it[KEY_FULL_SIZE_ICON_POS] }

    suspend fun saveFullSizeIconPosition(pos: String) {
        context.dataStore.edit { it[KEY_FULL_SIZE_ICON_POS] = pos }
    }

    fun getButtonStackOrientation(): Flow<String?> = context.dataStore.data.map { it[KEY_BUTTON_STACK_ORIENTATION] }

    suspend fun saveButtonStackOrientation(orientation: String) {
        context.dataStore.edit { it[KEY_BUTTON_STACK_ORIENTATION] = orientation }
    }

    fun getButtonStackStyle(): Flow<String?> = context.dataStore.data.map { it[KEY_BUTTON_STACK_STYLE] }

    suspend fun saveButtonStackStyle(style: String) {
        context.dataStore.edit { it[KEY_BUTTON_STACK_STYLE] = style }
    }

    fun getButtonVisibility(): Flow<String?> = context.dataStore.data.map { it[KEY_BUTTON_VISIBILITY] }

    suspend fun saveButtonVisibility(visibility: String) {
        context.dataStore.edit { it[KEY_BUTTON_VISIBILITY] = visibility }
    }

    fun getActionButtonSize(): Flow<Int?> = context.dataStore.data.map { it[KEY_ACTION_BUTTON_SIZE] }

    suspend fun saveActionButtonSize(percent: Int) {
        context.dataStore.edit { it[KEY_ACTION_BUTTON_SIZE] = percent }
    }

    /** Clears everything the Action Buttons screen edits so the flows fall back to their defaults. */
    suspend fun resetActionButtons() {
        context.dataStore.edit {
            it.remove(KEY_FULLSCREEN_ICON_POS)
            it.remove(KEY_IMMICH_ICON_POS)
            it.remove(KEY_CARD_DISPLAY_ICON_POS)
            it.remove(KEY_MUTE_ICON_POS)
            it.remove(KEY_DOWNLOAD_ICON_POS)
            it.remove(KEY_SHARE_ICON_POS)
            it.remove(KEY_INFO_ICON_POS)
            it.remove(KEY_FULL_SIZE_ICON_POS)
            it.remove(KEY_PEOPLE_ICON_POS)
            it.remove(KEY_BUTTON_STACK_ORIENTATION)
            it.remove(KEY_BUTTON_STACK_STYLE)
            it.remove(KEY_BUTTON_VISIBILITY)
            it.remove(KEY_ACTION_BUTTON_SIZE)
            it.remove(KEY_SHOW_FULLSCREEN_ICON)
            it.remove(KEY_SHOW_IMMICH_ICON)
            it.remove(KEY_SHOW_CARD_DISPLAY_ICON)
            it.remove(KEY_SHOW_MUTE_ICON)
            it.remove(KEY_SHOW_DOWNLOAD_ICON)
            it.remove(KEY_SHOW_SHARE_ICON)
            it.remove(KEY_SHOW_INFO_ICON)
            it.remove(KEY_SHOW_FULL_SIZE_ICON)
            it.remove(KEY_SHOW_PEOPLE_ICON)
            it.remove(KEY_KEEP_FULL_RESOLUTION)
            it.remove(KEY_IMMICH_OPEN_MODE)
        }
    }

    /** Clears everything the Interactions screen edits so the flows fall back to their defaults. */
    suspend fun resetInteractions() {
        context.dataStore.edit {
            it.remove(KEY_SHOW_TOOLBAR_LABELS)
            it.remove(KEY_SHOW_ADD_TO_ALBUM)
            it.remove(KEY_SHOW_SWIPE_BUTTONS)
            it.remove(KEY_SHOW_ARCHIVE)
            it.remove(KEY_SHOW_LOCK)
            it.remove(KEY_SHOW_FAVORITE)
            it.remove(KEY_AUTO_NEXT_ON_FAV)
            it.remove(KEY_TOOLBAR_BUTTON_ORDER)
            it.remove(KEY_TAP_TO_SWIPE)
            it.remove(KEY_DOUBLE_TAP_ENABLED)
            it.remove(KEY_DOUBLE_TAP_ACTION)
        }
    }

    /** Clears everything the Swipe actions screen edits so the flows fall back to their defaults. */
    suspend fun resetSwipeActions() {
        context.dataStore.edit {
            it.remove(KEY_SWIPE_LEFT_ACTION)
            it.remove(KEY_SWIPE_RIGHT_ACTION)
            it.remove(KEY_SWIPE_DOWN_ACTION)
            it.remove(KEY_SWIPE_UP_ACTION)
            it.remove(KEY_FULLSCREEN_SWIPE_DOWN_USES_ACTION)
        }
    }

    fun isShowFullscreenIcon(): Flow<Boolean> = context.dataStore.data.map { it[KEY_SHOW_FULLSCREEN_ICON] ?: true }
    suspend fun saveShowFullscreenIcon(show: Boolean) { context.dataStore.edit { it[KEY_SHOW_FULLSCREEN_ICON] = show } }

    fun isShowImmichIcon(): Flow<Boolean> = context.dataStore.data.map { it[KEY_SHOW_IMMICH_ICON] ?: false }
    suspend fun saveShowImmichIcon(show: Boolean) { context.dataStore.edit { it[KEY_SHOW_IMMICH_ICON] = show } }

    fun isShowCardDisplayIcon(): Flow<Boolean> = context.dataStore.data.map { it[KEY_SHOW_CARD_DISPLAY_ICON] ?: true }
    suspend fun saveShowCardDisplayIcon(show: Boolean) { context.dataStore.edit { it[KEY_SHOW_CARD_DISPLAY_ICON] = show } }

    fun isShowMuteIcon(): Flow<Boolean> = context.dataStore.data.map { it[KEY_SHOW_MUTE_ICON] ?: true }
    suspend fun saveShowMuteIcon(show: Boolean) { context.dataStore.edit { it[KEY_SHOW_MUTE_ICON] = show } }

    fun isShowDownloadIcon(): Flow<Boolean> = context.dataStore.data.map { it[KEY_SHOW_DOWNLOAD_ICON] ?: true }
    suspend fun saveShowDownloadIcon(show: Boolean) { context.dataStore.edit { it[KEY_SHOW_DOWNLOAD_ICON] = show } }

    fun isShowShareIcon(): Flow<Boolean> = context.dataStore.data.map { it[KEY_SHOW_SHARE_ICON] ?: false }
    suspend fun saveShowShareIcon(show: Boolean) { context.dataStore.edit { it[KEY_SHOW_SHARE_ICON] = show } }

    fun isShowInfoIcon(): Flow<Boolean> = context.dataStore.data.map { it[KEY_SHOW_INFO_ICON] ?: false }
    suspend fun saveShowInfoIcon(show: Boolean) { context.dataStore.edit { it[KEY_SHOW_INFO_ICON] = show } }

    // Off by default: the face.* / person.* permissions are optional, so most existing API keys lack them.
    fun isShowPeopleIcon(): Flow<Boolean> = context.dataStore.data.map { it[KEY_SHOW_PEOPLE_ICON] ?: false }
    suspend fun saveShowPeopleIcon(show: Boolean) { context.dataStore.edit { it[KEY_SHOW_PEOPLE_ICON] = show } }

    fun isShowFullSizeIcon(): Flow<Boolean> = context.dataStore.data.map { it[KEY_SHOW_FULL_SIZE_ICON] ?: true }
    suspend fun saveShowFullSizeIcon(show: Boolean) { context.dataStore.edit { it[KEY_SHOW_FULL_SIZE_ICON] = show } }

    fun isKeepFullResolution(): Flow<Boolean> = context.dataStore.data.map { it[KEY_KEEP_FULL_RESOLUTION] ?: false }
    suspend fun saveKeepFullResolution(keep: Boolean) { context.dataStore.edit { it[KEY_KEEP_FULL_RESOLUTION] = keep } }

    fun isDefaultLayoutGrid(): Flow<Boolean> = context.dataStore.data.map { it[KEY_DEFAULT_LAYOUT_GRID] ?: false }

    suspend fun saveDefaultLayoutGrid(isGrid: Boolean) {
        context.dataStore.edit { it[KEY_DEFAULT_LAYOUT_GRID] = isGrid }
    }

    fun isShowFavorite(): Flow<Boolean> = context.dataStore.data.map { it[KEY_SHOW_FAVORITE] ?: true }
    suspend fun saveShowFavorite(show: Boolean) { context.dataStore.edit { it[KEY_SHOW_FAVORITE] = show } }

    fun isAutoNextOnFav(): Flow<Boolean> = context.dataStore.data.map { it[KEY_AUTO_NEXT_ON_FAV] ?: false }
    suspend fun saveAutoNextOnFav(autoNext: Boolean) { context.dataStore.edit { it[KEY_AUTO_NEXT_ON_FAV] = autoNext } }

    fun isIncludeArchived(): Flow<Boolean> = context.dataStore.data.map { it[KEY_INCLUDE_ARCHIVED] ?: true }
    suspend fun saveIncludeArchived(include: Boolean) { context.dataStore.edit { it[KEY_INCLUDE_ARCHIVED] = include } }

    fun isSortOthersPhotos(): Flow<Boolean> = context.dataStore.data.map { it[KEY_SORT_OTHERS_PHOTOS] ?: false }
    suspend fun saveSortOthersPhotos(sort: Boolean) { context.dataStore.edit { it[KEY_SORT_OTHERS_PHOTOS] = sort } }

    fun getSortOrder(): Flow<String?> = context.dataStore.data.map { it[KEY_SORT_ORDER] }
    suspend fun saveSortOrder(order: String) { context.dataStore.edit { it[KEY_SORT_ORDER] = order } }

    fun isShowSwipeButtons(): Flow<Boolean> = context.dataStore.data.map { it[KEY_SHOW_SWIPE_BUTTONS] ?: false }
    suspend fun saveShowSwipeButtons(show: Boolean) { context.dataStore.edit { it[KEY_SHOW_SWIPE_BUTTONS] = show } }

    fun isShowArchiveButton(): Flow<Boolean> = context.dataStore.data.map { it[KEY_SHOW_ARCHIVE] ?: true }
    suspend fun saveShowArchiveButton(show: Boolean) { context.dataStore.edit { it[KEY_SHOW_ARCHIVE] = show } }

    fun isShowLockButton(): Flow<Boolean> = context.dataStore.data.map { it[KEY_SHOW_LOCK] ?: false }
    suspend fun saveShowLockButton(show: Boolean) { context.dataStore.edit { it[KEY_SHOW_LOCK] = show } }

    fun isShowAddToAlbumButton(): Flow<Boolean> = context.dataStore.data.map { it[KEY_SHOW_ADD_TO_ALBUM] ?: true }
    suspend fun saveShowAddToAlbumButton(show: Boolean) { context.dataStore.edit { it[KEY_SHOW_ADD_TO_ALBUM] = show } }

    fun isShowToolbarLabels(): Flow<Boolean> = context.dataStore.data.map { it[KEY_SHOW_TOOLBAR_LABELS] ?: true }
    suspend fun saveShowToolbarLabels(show: Boolean) { context.dataStore.edit { it[KEY_SHOW_TOOLBAR_LABELS] = show } }

    fun isShowTimeline(): Flow<Boolean> = context.dataStore.data.map { it[KEY_SHOW_TIMELINE] ?: true }
    suspend fun saveShowTimeline(show: Boolean) { context.dataStore.edit { it[KEY_SHOW_TIMELINE] = show } }

    fun getToolbarButtonOrder(): Flow<String?> = context.dataStore.data.map { it[KEY_TOOLBAR_BUTTON_ORDER] }
    suspend fun saveToolbarButtonOrder(order: String) { context.dataStore.edit { it[KEY_TOOLBAR_BUTTON_ORDER] = order } }

    fun getRecentAlbumIds(): Flow<String?> = context.dataStore.data.map { it[KEY_RECENT_ALBUM_IDS] }
    suspend fun addRecentAlbumId(albumId: String) {
        context.dataStore.edit { prefs ->
            val others = prefs[KEY_RECENT_ALBUM_IDS].orEmpty().split(",").filter { it.isNotEmpty() && it != albumId }
            prefs[KEY_RECENT_ALBUM_IDS] = (listOf(albumId) + others).take(MAX_RECENT_ALBUMS).joinToString(",")
        }
    }

    // "userId:albumId" entries for albums whose photos all belong to someone else.
    fun getNothingToSortAlbums(): Flow<Set<String>> = context.dataStore.data.map { it[KEY_NOTHING_TO_SORT_ALBUMS] ?: emptySet() }
    suspend fun setNothingToSortAlbum(entry: String, nothingToSort: Boolean) {
        context.dataStore.edit { prefs ->
            val current = prefs[KEY_NOTHING_TO_SORT_ALBUMS] ?: emptySet()
            prefs[KEY_NOTHING_TO_SORT_ALBUMS] = if (nothingToSort) current + entry else current - entry
        }
    }

    fun isBackupWarningShown(): Flow<Boolean> = context.dataStore.data.map { it[KEY_BACKUP_WARNING_SHOWN] ?: false }
    suspend fun saveBackupWarningShown(shown: Boolean) { context.dataStore.edit { it[KEY_BACKUP_WARNING_SHOWN] = shown } }

    fun isSyncLocalDeletion(): Flow<Boolean> = context.dataStore.data.map { it[KEY_SYNC_LOCAL_DELETION] ?: false }
    suspend fun saveSyncLocalDeletion(sync: Boolean) { context.dataStore.edit { it[KEY_SYNC_LOCAL_DELETION] = sync } }

    fun isTrashLocalDeletion(): Flow<Boolean> = context.dataStore.data.map { it[KEY_TRASH_LOCAL_DELETION] ?: true }

    fun isTapToSwipeEnabled(): Flow<Boolean> = context.dataStore.data.map { it[KEY_TAP_TO_SWIPE] ?: false }
    suspend fun saveTapToSwipeEnabled(enabled: Boolean) { context.dataStore.edit { it[KEY_TAP_TO_SWIPE] = enabled } }

    fun isDoubleTapEnabled(): Flow<Boolean> = context.dataStore.data.map { it[KEY_DOUBLE_TAP_ENABLED] ?: true }
    suspend fun saveDoubleTapEnabled(enabled: Boolean) { context.dataStore.edit { it[KEY_DOUBLE_TAP_ENABLED] = enabled } }

    fun getDoubleTapAction(): Flow<String?> = context.dataStore.data.map { it[KEY_DOUBLE_TAP_ACTION] }
    suspend fun saveDoubleTapAction(action: String) { context.dataStore.edit { it[KEY_DOUBLE_TAP_ACTION] = action } }

    fun getSwipeLeftAction(): Flow<String?> = context.dataStore.data.map { it[KEY_SWIPE_LEFT_ACTION] }
    fun getSwipeRightAction(): Flow<String?> = context.dataStore.data.map { it[KEY_SWIPE_RIGHT_ACTION] }
    fun getSwipeDownAction(): Flow<String?> = context.dataStore.data.map { it[KEY_SWIPE_DOWN_ACTION] }
    suspend fun saveSwipeDownAction(action: String) { context.dataStore.edit { it[KEY_SWIPE_DOWN_ACTION] = action } }
    fun getSwipeUpAction(): Flow<String?> = context.dataStore.data.map { it[KEY_SWIPE_UP_ACTION] }
    suspend fun saveSwipeUpAction(action: String) { context.dataStore.edit { it[KEY_SWIPE_UP_ACTION] = action } }

    fun isFullscreenSwipeDownUsesAction(): Flow<Boolean> = context.dataStore.data.map { it[KEY_FULLSCREEN_SWIPE_DOWN_USES_ACTION] ?: false }
    suspend fun saveFullscreenSwipeDownUsesAction(enabled: Boolean) { context.dataStore.edit { it[KEY_FULLSCREEN_SWIPE_DOWN_USES_ACTION] = enabled } }
    suspend fun saveSwipeActions(left: String, right: String) {
        context.dataStore.edit {
            it[KEY_SWIPE_LEFT_ACTION] = left
            it[KEY_SWIPE_RIGHT_ACTION] = right
        }
    }

    suspend fun initializeTutorialStateForInstallOrUpgrade() {
        context.dataStore.edit { prefs ->
            val hasExistingAccount = prefs[KEY_BASE_URL] != null || prefs[KEY_API_KEY] != null
            val usedBefore = hasExistingAccount || prefs[KEY_INITIAL_INSTALL_PROCESSED] == true
            whatsNewSeenAtStart(prefs[KEY_WHATS_NEW_SEEN], usedBefore)?.let { prefs[KEY_WHATS_NEW_SEEN] = it }

            if (prefs[KEY_INITIAL_INSTALL_PROCESSED] != true) {
                if (prefs[KEY_HAS_COMPLETED_SWIPE_TUTORIAL] == null) {
                    prefs[KEY_HAS_COMPLETED_SWIPE_TUTORIAL] = hasExistingAccount
                }
                if (prefs[KEY_HAS_COMPLETED_DUPLICATES_TUTORIAL] == null) {
                    prefs[KEY_HAS_COMPLETED_DUPLICATES_TUTORIAL] = hasExistingAccount
                }
                prefs[KEY_INITIAL_INSTALL_PROCESSED] = true
            }
        }
    }

    fun hasCompletedSwipeTutorial(): Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_HAS_COMPLETED_SWIPE_TUTORIAL] ?: (prefs[KEY_BASE_URL] != null || prefs[KEY_API_KEY] != null)
    }
    suspend fun setHasCompletedSwipeTutorial(completed: Boolean) { context.dataStore.edit { it[KEY_HAS_COMPLETED_SWIPE_TUTORIAL] = completed } }

    fun hasCompletedDuplicatesTutorial(): Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_HAS_COMPLETED_DUPLICATES_TUTORIAL] ?: (prefs[KEY_BASE_URL] != null || prefs[KEY_API_KEY] != null)
    }
    suspend fun setHasCompletedDuplicatesTutorial(completed: Boolean) { context.dataStore.edit { it[KEY_HAS_COMPLETED_DUPLICATES_TUTORIAL] = completed } }

    fun getWhatsNewSeen(): Flow<String?> = context.dataStore.data.map { it[KEY_WHATS_NEW_SEEN] }
    suspend fun saveWhatsNewSeen(release: String) { context.dataStore.edit { it[KEY_WHATS_NEW_SEEN] = release } }

    fun skipDeepAnalyzeConfirmation(): Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_SKIP_DEEP_ANALYZE_CONFIRMATION] ?: false
    }
    suspend fun setSkipDeepAnalyzeConfirmation(skip: Boolean) { context.dataStore.edit { it[KEY_SKIP_DEEP_ANALYZE_CONFIRMATION] = skip } }

    suspend fun resetTutorials() {
        context.dataStore.edit {
            it[KEY_HAS_COMPLETED_SWIPE_TUTORIAL] = false
            it[KEY_HAS_COMPLETED_DUPLICATES_TUTORIAL] = false
        }
    }

    fun isReminderEnabled(): Flow<Boolean> = context.dataStore.data.map { it[KEY_REMINDER_ENABLED] ?: false }
    suspend fun saveReminderEnabled(enabled: Boolean) { context.dataStore.edit { it[KEY_REMINDER_ENABLED] = enabled } }

    fun getReminderInterval(): Flow<String?> = context.dataStore.data.map { it[KEY_REMINDER_INTERVAL] }
    suspend fun saveReminderInterval(interval: String) { context.dataStore.edit { it[KEY_REMINDER_INTERVAL] = interval } }

    fun getReminderCustomMinDays(): Flow<Long> = context.dataStore.data.map { it[KEY_REMINDER_CUSTOM_MIN_DAYS] ?: 3L }
    suspend fun saveReminderCustomMinDays(days: Long) { context.dataStore.edit { it[KEY_REMINDER_CUSTOM_MIN_DAYS] = days } }

    fun getReminderCustomMaxDays(): Flow<Long> = context.dataStore.data.map { it[KEY_REMINDER_CUSTOM_MAX_DAYS] ?: 7L }
    suspend fun saveReminderCustomMaxDays(days: Long) { context.dataStore.edit { it[KEY_REMINDER_CUSTOM_MAX_DAYS] = days } }

    /** Logs out: removes only the active session. App settings and saved server URLs are kept. */
    suspend fun clearSession() {
        context.dataStore.edit {
            it.remove(KEY_BASE_URL)
            it.remove(KEY_API_KEY)
            it.remove(KEY_USER_ID)
        }
    }
}
