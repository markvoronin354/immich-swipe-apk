package com.markvoronin.immichswipe.feature.home.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.markvoronin.immichswipe.domain.model.Album
import com.markvoronin.immichswipe.feature.home.AlbumStatus

internal const val AlbumGridColumns = 3
internal const val AlbumGridTileAspectRatio = 0.8f
internal val AlbumGridSidePadding = 16.dp
internal val AlbumGridSpacing = 8.dp

internal val AlbumFadeLength = 32.dp
internal val AlbumListThumbnailSize = 60.dp

/** From the start of the screen: the list's own padding and that of its rows. */
internal val AlbumListThumbnailInset = 32.dp

/** Content type of the albums in the list, as opposed to its headers. */
internal const val AlbumContentType = "album"

private const val MaxCoversPerSection = 10_000

/** Where the albums join the cascade of the home screen, after the top bar and the search field. */
internal const val FirstAlbumCascadeIndex = 2

/** The order of the album sections, in both layouts. */
internal val AlbumSectionOrder = listOf(
    AlbumStatus.VIRTUAL,
    AlbumStatus.IN_PROGRESS,
    AlbumStatus.NOT_STARTED,
    AlbumStatus.COMPLETED
)

/** Lazy item key of an album in [status], in both layouts. */
internal fun albumItemKey(status: AlbumStatus, album: Album) = "album_${status.name}_${album.id}"

/** Stacking order of an album's cover while it flies between the layouts, unique across the sections. */
internal fun albumCoverOrder(status: AlbumStatus, indexInSection: Int): Int =
    AlbumSectionOrder.indexOf(status) * MaxCoversPerSection + indexInSection + 1

/** Width of a grid tile when the grid is [gridWidth] wide. */
internal fun albumGridTileWidth(gridWidth: Dp): Dp =
    (gridWidth - AlbumGridSidePadding * 2 - AlbumGridSpacing * (AlbumGridColumns - 1)) / AlbumGridColumns

/**
 * Where the row of [itemIndex] would start in a list that only shows the rows [firstIndex] to [lastIndex], if the
 * rows it doesn't show are all [rowHeight] high.
 */
internal fun estimateRowTop(
    itemIndex: Int,
    firstIndex: Int,
    firstTop: Int,
    lastIndex: Int,
    lastBottom: Int,
    rowHeight: Int,
): Int = if (itemIndex < firstIndex) {
    firstTop - (firstIndex - itemIndex) * rowHeight
} else {
    lastBottom + (itemIndex - lastIndex - 1) * rowHeight
}

/** How many albums each section on screen lists under its header, top to bottom. A collapsed section lists none. */
internal fun albumSectionSizes(
    groupedAlbums: Map<AlbumStatus, List<Album>>,
    collapsedCategories: Set<AlbumStatus>,
): List<Int> = AlbumSectionOrder.mapNotNull { status ->
    val albums = groupedAlbums[status]
    when {
        albums.isNullOrEmpty() -> null
        status in collapsedCategories -> 0
        else -> albums.size
    }
}

/**
 * The first item of the grid row that holds [itemIndex]. Both layouts list the same headers and albums in the same
 * order, so an item has the same index in each; only the grid puts several on a row. Headers have a row of their own.
 */
internal fun gridRowStart(itemIndex: Int, sectionSizes: List<Int>, columns: Int = AlbumGridColumns): Int {
    var header = 0
    for (size in sectionSizes) {
        if (itemIndex == header) return header
        val firstAlbum = header + 1
        if (itemIndex < firstAlbum + size) return itemIndex - (itemIndex - firstAlbum) % columns
        header = firstAlbum + size
    }
    return itemIndex
}

/**
 * Scrolls the hidden layout to what the visible one shows at the top. It stays put if it's already on that grid row,
 * so switching back and forth doesn't creep up the list.
 */
internal fun alignHiddenAlbumLayout(
    isGridVisible: Boolean,
    listState: LazyListState,
    gridState: LazyGridState,
    sectionSizes: List<Int>,
) {
    val listIndex = listState.firstVisibleItemIndex
    val gridIndex = gridState.firstVisibleItemIndex
    if (gridRowStart(listIndex, sectionSizes) == gridRowStart(gridIndex, sectionSizes)) return
    if (isGridVisible) listState.requestScrollToItem(gridIndex) else gridState.requestScrollToItem(listIndex)
}
