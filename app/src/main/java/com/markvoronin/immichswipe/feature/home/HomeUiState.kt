package com.markvoronin.immichswipe.feature.home

import com.markvoronin.immichswipe.core.AppTheme
import com.markvoronin.immichswipe.core.ConnectionStatus
import com.markvoronin.immichswipe.core.PlaybackBehavior
import com.markvoronin.immichswipe.core.SortOrder
import com.markvoronin.immichswipe.domain.model.AccountSummary
import com.markvoronin.immichswipe.domain.model.Album
import com.markvoronin.immichswipe.domain.model.User


enum class HomeTab {
    HOME, SWIPE,
}


data class HomeUiState(
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val user: User? = null,
    val albums: List<Album> = emptyList(),
    val currentTab: HomeTab = HomeTab.HOME,
    val selectedAlbum: Album? = null,
    val error: String? = null,
    // When the error is a refusal (403): the permissions the API key lacks, if the server says.
    val missingPermissions: List<String> = emptyList(),
    val playbackBehavior: PlaybackBehavior = PlaybackBehavior.PAUSE_OTHERS,
    val showProfilePopup: Boolean = false,
    val themeMode: AppTheme = AppTheme.SYSTEM,
    val previousTab: HomeTab = HomeTab.HOME,
    val albumTreatedCounts: Map<String, Int> = emptyMap(),
    val albumUnsyncedChanges: Map<String, Int> = emptyMap(),
    // Albums in which every photo belongs to someone else.
    val nothingToSortAlbumIds: Set<String> = emptySet(),
    val isGridView: Boolean = false,
    val searchQuery: String = "",
    val connectionStatus: ConnectionStatus = ConnectionStatus(),
    val baseUrl: String = "",
    val allAssetsCount: Int = 0,
    val orphansCount: Int = 0,
    val duplicatesCount: Int = 0,
    val includeArchived: Boolean = false,
    val sortOrder: SortOrder = SortOrder.CHRONOLOGICAL_DESC,
    val virtualNames: Map<String, String> = emptyMap(),
    val showStatsPopup: Boolean = false,
    val stats: StatsUiData = StatsUiData(),
    val collapsedCategories: Set<AlbumStatus> = setOf(
        AlbumStatus.IN_PROGRESS,
        AlbumStatus.NOT_STARTED,
        AlbumStatus.COMPLETED
    ),
    val savedAccounts: List<AccountSummary> = emptyList(),
    val isLoggingInToAnotherAccount: Boolean = false,
    val showBackupWarning: Boolean = false,
    val showWhatsNew: Boolean = false,
    // Whether the "What's new" popup shows the notes of past releases from the start, without tapping a button.
    val withPastNews: Boolean = false,
    val selectedAlbumIds: Set<String> = emptySet(),
    // Non-null while the dialog to delete the selected albums is open.
    val albumDeletion: AlbumDeletion? = null
) {

    // An album that is gone after a refresh drops out of the selection.
    val selectedAlbums: List<Album>
        get() = albums.filter { it.id in selectedAlbumIds }

    fun canDelete(album: Album): Boolean = user?.let { album.canDelete(it.id) } == true

    val filteredAlbums: List<Album>
        get() {
            val virtuals = mutableListOf<Album>()
            
            // 1. All Assets
            if (allAssetsCount > 0) {
                virtuals.add(Album(
                    id = Album.VIRTUAL_ALL_ID,
                    albumName = virtualNames[Album.VIRTUAL_ALL_ID].orEmpty(),
                    assetCount = allAssetsCount,
                    albumThumbnailAssetId = null
                ))
            }

            // 3. Orphans
            if (orphansCount > 0) {
                virtuals.add(Album(
                    id = Album.VIRTUAL_ORPHANS_ID,
                    albumName = virtualNames[Album.VIRTUAL_ORPHANS_ID].orEmpty(),
                    assetCount = orphansCount,
                    albumThumbnailAssetId = null
                ))
            }

            // 4. Duplicates
            if (duplicatesCount > 0) {
                virtuals.add(Album(
                    id = Album.VIRTUAL_DUPLICATES_ID,
                    albumName = virtualNames[Album.VIRTUAL_DUPLICATES_ID].orEmpty(),
                    assetCount = duplicatesCount,
                    albumThumbnailAssetId = null
                ))
            }

            val baseList = virtuals + albums

            return if (searchQuery.isBlank()) {
                baseList
            } else {
                baseList.filter { album ->
                    val nameToMatch = virtualNames[album.id] ?: album.albumName
                    val descToMatch = album.description.orEmpty()
                    nameToMatch.contains(searchQuery, ignoreCase = true) || 
                            descToMatch.contains(searchQuery, ignoreCase = true)
                }
            }
        }


    val groupedAlbums: Map<AlbumStatus, List<Album>>
        get() {
            val filtered = filteredAlbums
            return filtered.groupBy { statusOf(it) }
        }

    fun statusOf(album: Album): AlbumStatus {
        if (album.isVirtual) return AlbumStatus.VIRTUAL
        // Nothing here for you to do, so it shouldn't sit under "Not started".
        if (album.assetCount == 0 || album.id in nothingToSortAlbumIds) return AlbumStatus.COMPLETED

        val treated = albumTreatedCounts[album.id] ?: 0
        return when {
            treated == 0 -> AlbumStatus.NOT_STARTED
            treated >= album.assetCount -> AlbumStatus.COMPLETED
            else -> AlbumStatus.IN_PROGRESS
        }
    }
}


/** The state of the dialog to delete albums. [failed] is set once some of them could not be deleted. */
data class AlbumDeletion(
    val isRunning: Boolean = false,
    val failed: Boolean = false,
    // When the server refused because the API key lacks a permission: which one.
    val missingPermission: String? = null
)


data class StatsUiData(
    val totalDeleted: Int = 0,
    val totalBytesSaved: Long = 0,
    val totalKept: Int = 0,
    val totalArchived: Int = 0,
    val totalLocked: Int = 0,
    val totalAlbums: Int = 0,
    val completedAlbums: Int = 0,
    val weeklyDeleted: Int = 0,
    val weeklyBytesSaved: Long = 0
) {
    val totalSwiped: Int get() = totalDeleted + totalKept + totalArchived + totalLocked
    
    val distribution: Map<String, Float> get() {
        val total = totalSwiped.toFloat()
        if (total == 0f) return emptyMap()
        return mapOf(
            "KEEP" to totalKept / total,
            "DELETE" to totalDeleted / total,
            "ARCHIVE" to totalArchived / total,
            "LOCK" to totalLocked / total
        )
    }
}


enum class AlbumStatus {
    IN_PROGRESS,
    NOT_STARTED,
    COMPLETED,
    VIRTUAL
}
