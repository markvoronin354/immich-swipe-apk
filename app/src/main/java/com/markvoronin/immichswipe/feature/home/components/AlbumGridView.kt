package com.markvoronin.immichswipe.feature.home.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import com.kyant.backdrop.backdrops.layerBackdrop
import com.markvoronin.immichswipe.R
import com.markvoronin.immichswipe.domain.model.Album
import com.markvoronin.immichswipe.feature.common.CascadeClock
import com.markvoronin.immichswipe.feature.common.cascadeIn
import com.markvoronin.immichswipe.feature.home.AlbumStatus
import com.markvoronin.immichswipe.feature.settings.components.verticalFadingEdges
import com.markvoronin.immichswipe.ui.theme.CompletedGreen
import com.markvoronin.immichswipe.ui.theme.OnUnsyncedBadge
import com.markvoronin.immichswipe.ui.theme.ReliefDepth
import com.markvoronin.immichswipe.ui.theme.UnsyncedBadge
import com.markvoronin.immichswipe.ui.theme.castShadow
import com.markvoronin.immichswipe.ui.theme.hasOwnSurfaces
import com.markvoronin.immichswipe.ui.theme.raised
import com.markvoronin.immichswipe.ui.theme.rememberFrostBackdrop
import com.markvoronin.immichswipe.ui.theme.virtualGold
import kotlinx.coroutines.launch

@Composable
internal fun AlbumGrid(
    state: LazyGridState,
    groupedAlbums: Map<AlbumStatus, List<Album>>,
    treatedCounts: Map<String, Int>,
    unsyncedChanges: Map<String, Int>,
    nothingToSortAlbumIds: Set<String>,
    collapsedCategories: Set<AlbumStatus>,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onAlbumClick: (Album) -> Unit,
    onToggleCategory: (AlbumStatus) -> Unit,
    selection: AlbumSelection,
    cascade: CascadeClock,
    modifier: Modifier = Modifier,
    baseUrl: String = "",
) {
    val sectionExpansions = rememberSectionExpansions(collapsedCategories)
    val animatedRowLimit = rememberAnimatedRowLimit(itemsPerRow = AlbumGridColumns)
    val isSwitching = isAlbumLayoutSwitching()
    var gridCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }

    val showScrollToTop by remember { derivedStateOf { state.firstVisibleItemIndex >= 15 } }
    val scrollToTopBackdrop = rememberFrostBackdrop()

    Box(modifier = modifier.fillMaxSize()) {
        ExpressivePullToRefresh(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier
                .fillMaxSize()
                .then(if (scrollToTopBackdrop != null && showScrollToTop) Modifier.layerBackdrop(scrollToTopBackdrop) else Modifier)
        ) {
            LazyVerticalGrid(
                state = state,
                columns = GridCells.Fixed(AlbumGridColumns),
                modifier = Modifier
                    .fillMaxSize()
                    .verticalFadingEdges(state, AlbumFadeLength, enabled = { !isSwitching() })
                    .onPlaced { gridCoordinates = it },
                contentPadding = PaddingValues(start = AlbumGridSidePadding, top = 16.dp, end = AlbumGridSidePadding, bottom = 85.dp),
                horizontalArrangement = Arrangement.spacedBy(AlbumGridSpacing)
            ) {
                val firstStatus = AlbumSectionOrder.firstOrNull { !groupedAlbums[it].isNullOrEmpty() }
                var cascadeIndex = FirstAlbumCascadeIndex

                AlbumSectionOrder.forEach { status ->
                    val albumsInStatus = groupedAlbums[status]
                    if (!albumsInStatus.isNullOrEmpty()) {
                        val isCollapsed = collapsedCategories.contains(status)
                        val headerIndex = cascadeIndex++

                        item(
                            span = { GridItemSpan(maxLineSpan) },
                            key = albumHeaderKey(status.name)
                        ) {
                            val statusLabel = when(status) {
                                AlbumStatus.IN_PROGRESS -> stringResource(R.string.home_status_in_progress)
                                AlbumStatus.NOT_STARTED -> stringResource(R.string.home_status_not_started)
                                AlbumStatus.COMPLETED -> stringResource(R.string.home_status_completed)
                                AlbumStatus.VIRTUAL -> stringResource(R.string.home_status_virtual)
                            }
                            SectionHeader(
                                label = statusLabel,
                                count = albumsInStatus.size,
                                isCollapsed = isCollapsed,
                                attachedBelow = false,
                                labelColor = if (status == AlbumStatus.VIRTUAL)
                                    virtualGold()
                                else
                                    MaterialTheme.colorScheme.primary,
                                onClick = { onToggleCategory(status) },
                                modifier = Modifier
                                    .animateItem(placementSpec = null)
                                    .cascadeIn(cascade, headerIndex)
                                    .padding(top = if (status == firstStatus) 0.dp else 16.dp)
                                    .raised(RoundedCornerShape(28.dp))
                            )
                        }

                        // Cells are emitted only while expanded or animating. All cells of a section
                        // shrink/grow together, so content below follows in lockstep.
                        val expansion = sectionExpansions.getValue(status)
                        if (expansion.rowsPresent) {
                            cascadeIndex += (albumsInStatus.size + AlbumGridColumns - 1) / AlbumGridColumns
                            itemsIndexed(
                                items = if (expansion.settled) albumsInStatus else albumsInStatus.take(animatedRowLimit),
                                key = { _, album -> albumItemKey(status, album) }
                            ) { index, album ->
                                AlbumGridItem(
                                    album = album,
                                    treatedCount = treatedCounts[album.id] ?: 0,
                                    unsyncedCount = unsyncedChanges[album.id] ?: 0,
                                    nothingToSort = album.assetCount == 0 || album.id in nothingToSortAlbumIds,
                                    baseUrl = baseUrl,
                                    onClick = { if (selection.isActive) selection.onToggle(album) else onAlbumClick(album) },
                                    onLongClick = if (album.isVirtual) null else ({ selection.onToggle(album) }),
                                    selectState = selection.stateOf(album),
                                    nameViewport = { gridCoordinates },
                                    coverOrder = albumCoverOrder(status, index),
                                    isOnScreen = {
                                        val key = albumItemKey(status, album)
                                        state.layoutInfo.visibleItemsInfo.any { it.key == key }
                                    },
                                    modifier = Modifier
                                        .animateItem(placementSpec = null)
                                        // Row by row, and from the start of each row.
                                        .cascadeIn(cascade, headerIndex + 1 + index / AlbumGridColumns + index % AlbumGridColumns)
                                        .expandFraction { expansion.progress.value }
                                        .padding(top = 8.dp)
                                        .flyBeyondList(albumItemKey(status, album), albumCoverOrder(status, index))
                                )
                            }
                        }
                    }
                }
            }
        }

        val scope = rememberCoroutineScope()
        ScrollToTopButton(
            visible = showScrollToTop,
            onClick = { scope.launch { state.animateScrollToItem(0) } },
            backdrop = scrollToTopBackdrop,
            modifier = Modifier.align(Alignment.BottomCenter).aboveSharedCovers()
        )

        val scrollFraction by remember {
            derivedStateOf {
                val layoutInfo = state.layoutInfo
                if (layoutInfo.totalItemsCount > 0 && layoutInfo.visibleItemsInfo.isNotEmpty()) {
                    val firstItem = layoutInfo.visibleItemsInfo.first()
                    val totalItems = layoutInfo.totalItemsCount
                    (firstItem.index / 3f + (-firstItem.offset.y.toFloat() / firstItem.size.height.coerceAtLeast(1).toFloat())) / (totalItems / 3f)
                } else 0f
            }
        }
        val visibleFraction by remember {
            derivedStateOf {
                val layoutInfo = state.layoutInfo
                if (layoutInfo.totalItemsCount > 0 && layoutInfo.visibleItemsInfo.isNotEmpty()) {
                    val viewportHeight = layoutInfo.viewportSize.height.toFloat()
                    val averageItemHeight = layoutInfo.visibleItemsInfo.sumOf { it.size.height }.toFloat() / layoutInfo.visibleItemsInfo.size
                    (viewportHeight / averageItemHeight) / (layoutInfo.totalItemsCount / 3f)
                } else 1.0f
            }
        }

        val animatedOffset by animateFloatAsState(targetValue = scrollFraction.coerceIn(0f, 1f), animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(), label = "scrollbarOffset")
        val animatedHeight by animateFloatAsState(targetValue = visibleFraction.coerceIn(0.05f, 1.0f), animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(), label = "scrollbarHeight")

        if (visibleFraction < 1.0f) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 4.dp, top = 16.dp, bottom = 16.dp)
                    .fillMaxHeight()
                    .width(4.dp)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f), CircleShape)
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val height = maxHeight * animatedHeight
                    val offset = maxHeight * animatedOffset
                    Box(
                        modifier = Modifier
                            .offset(y = offset.coerceAtMost(maxHeight - height))
                            .fillMaxWidth()
                            .height(height)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.3f), CircleShape)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AlbumGridItem(
    album: Album,
    treatedCount: Int,
    unsyncedCount: Int,
    nothingToSort: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    selectState: AlbumSelectState,
    nameViewport: () -> LayoutCoordinates?,
    coverOrder: Int,
    isOnScreen: () -> Boolean,
    modifier: Modifier = Modifier,
    baseUrl: String = "",
) {
    val context = LocalContext.current
    val baseUrlClean = baseUrl.removeSuffix("/")
    val effectiveTreatedCount = if (album.assetCount > 0) treatedCount.coerceAtMost(album.assetCount) else treatedCount
    val progress = if (album.assetCount > 0) effectiveTreatedCount.toFloat() / album.assetCount else 0f
    val isCompleted = album.assetCount in 1..effectiveTreatedCount
    val hasUnsyncedChanges = unsyncedCount > 0
    val isSelecting = selectState != AlbumSelectState.NONE
    val isSelected = selectState == AlbumSelectState.SELECTED
    val isUnavailable = selectState == AlbumSelectState.UNAVAILABLE

    val motionScheme = MaterialTheme.motionScheme

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val corner by animateDpAsState(
        targetValue = if (isPressed) 24.dp else GridCoverCorner,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "cardCorner"
    )

    Card(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(AlbumGridTileAspectRatio)
            .alpha(if (isUnavailable) UnavailableAlbumAlpha else 1f)
            .raised(RoundedCornerShape(corner), ReliefDepth.MEDIUM, alpha = coverSurfaceAlpha())
            .clip(RoundedCornerShape(corner))
            .then(if (isSelecting) Modifier.semantics { selected = isSelected } else Modifier)
            // The card's own onClick has no long press.
            .combinedClickable(
                interactionSource = interactionSource,
                indication = ripple(),
                enabled = !isUnavailable,
                role = Role.Button,
                onLongClickLabel = stringResource(R.string.home_select_album),
                onLongClick = onLongClick,
                onClick = onClick
            ),
        // The cover brings its own background, so no empty card shows while it flies in from the list.
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        shape = RoundedCornerShape(corner)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val isVirtualCollection = album.id == Album.VIRTUAL_ALL_ID ||
                    album.id == Album.VIRTUAL_ORPHANS_ID ||
                    album.id == Album.VIRTUAL_DUPLICATES_ID

            if (!isVirtualCollection && album.albumThumbnailAssetId != null && baseUrlClean.isNotEmpty()) {
                val imageRequest = remember(album.albumThumbnailAssetId, baseUrlClean) {
                    albumCoverRequest(context, baseUrlClean, album.albumThumbnailAssetId)
                }

                SubcomposeAsyncImage(
                    model = imageRequest,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .sharedAlbumCover(album.id, coverOrder, GridCoverCorner, otherCorner = ListCoverCorner, isOnScreen)
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .coverScrim(isInGrid = true)
                        .then(if (isCompleted) Modifier.alpha(0.8f) else Modifier),
                    error = {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.BrokenImage,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                )
            } else {
                // Icon sits top-left so it never collides with the name at the bottom.
                Box(
                    modifier = Modifier
                        .sharedAlbumTile(
                            albumId = album.id,
                            order = coverOrder,
                            listPolygon = if (isVirtualCollection) virtualCollectionPolygon(album.id) else null,
                            isInGrid = true,
                            isOnScreen = isOnScreen
                        )
                        .fillMaxSize()
                        // Special collections use light pastel gradients: skip the dark scrim and use dark text.
                        .then(if (isVirtualCollection) Modifier else Modifier.coverScrim(isInGrid = true))
                        .virtualCollectionBackground(album.id, isInGrid = true)
                )
                // Same expressive shape as in list view, sized like the Settings item icons
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                        .sharedAlbumIcon(album.id, coverOrder, isOnScreen)
                        .size(40.dp)
                        .background(Color.Black.copy(alpha = 0.12f), virtualCollectionPolygon(album.id).toShape()),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = virtualCollectionIcon(album.id),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .sharedAlbumLabel(album.id, coverOrder, isInGrid = true, isOnScreen)
                    .fillMaxSize()
            ) {
                val labelColor = if (isVirtualCollection) Color.Black.copy(alpha = 0.87f) else Color.White

                // While selecting, the selection mark takes the badge's corner.
                if (isCompleted && !isSelecting) {
                    Surface(
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).castShadow(CircleShape, ReliefDepth.LOW),
                        color = CompletedGreen,
                        shape = CircleShape,
                        shadowElevation = if (hasOwnSurfaces()) 0.dp else 4.dp
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.padding(4.dp).size(16.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                ) {
                    if (hasUnsyncedChanges) {
                        Surface(
                            color = UnsyncedBadge,
                            contentColor = OnUnsyncedBadge,
                            shape = CircleShape,
                            modifier = Modifier.padding(bottom = 4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.home_unsynced_badge),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = album.albumName,
                        color = labelColor,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.sharedAlbumName(album.id, nameViewport)
                    )
                    // The tile is too narrow for the full wording, so only screen readers get it.
                    val progressText = albumProgressText(effectiveTreatedCount, album.assetCount, nothingToSort)
                    Text(
                        text = if (nothingToSort) {
                            stringResource(R.string.home_album_nothing_to_sort)
                        } else {
                            "%,d / %,d".format(effectiveTreatedCount, album.assetCount)
                        },
                        color = labelColor.copy(alpha = if (isVirtualCollection) 0.7f else 0.8f),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.semantics { contentDescription = progressText }
                    )
                }

                if (progress > 0 && !isCompleted) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .align(Alignment.BottomCenter),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = Color.Transparent,
                        gapSize = 0.dp,
                        drawStopIndicator = {}
                    )
                }
            }

            if (isSelecting && !isUnavailable) {
                val primary = MaterialTheme.colorScheme.primary
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (isSelected) {
                                Modifier
                                    .background(primary.copy(alpha = 0.2f))
                                    .border(3.dp, primary, RoundedCornerShape(corner))
                            } else Modifier
                        )
                )
                AlbumSelectMark(
                    isSelected = isSelected,
                    uncheckedColor = Color.White,
                    // The backing keeps the mark visible on any photo.
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.onPrimary else Color.Black.copy(alpha = 0.4f),
                            CircleShape
                        )
                )
            }
        }
    }
}
