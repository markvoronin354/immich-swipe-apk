package com.markvoronin.immichswipe.feature.swipe.components

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.media3.exoplayer.ExoPlayer
import com.markvoronin.immichswipe.R
import com.markvoronin.immichswipe.core.DoubleTapAction
import com.markvoronin.immichswipe.core.SwipeAction
import com.markvoronin.immichswipe.core.SortOrder
import com.markvoronin.immichswipe.domain.model.Album
import com.markvoronin.immichswipe.feature.common.SolidShapeLoadingIndicator
import com.markvoronin.immichswipe.feature.common.WavyLoadingBar
import com.markvoronin.immichswipe.feature.home.components.ErrorView
import com.markvoronin.immichswipe.feature.swipe.SwipeUiState
import com.markvoronin.immichswipe.feature.swipe.SwipeViewModel
import com.markvoronin.immichswipe.feature.swipe.models.SwipeCardActions
import com.markvoronin.immichswipe.feature.swipe.models.SwipeCardConfig
import com.markvoronin.immichswipe.feature.swipe.utils.supportsFullResolution

@Composable
fun SwipeCardDeck(
    uiState: SwipeUiState,
    viewModel: SwipeViewModel,
    sharedPlayer: ExoPlayer,
    albumDrop: AlbumDropState,
    modifier: Modifier = Modifier,
    onTopCardSwipeOffsetChanged: (Float) -> Unit = {}
) {
    // Shared by every card, so controls hidden by a long press stay hidden on the cards that follow.
    var controlsHidden by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val albumResultMessage = rememberAddToAlbumMessage()
    val ratingResultMessage = rememberRatingMessage()

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        if (uiState.isLoading && uiState.assets.isEmpty()) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                SolidShapeLoadingIndicator(size = 48.dp)
                if (uiState.syncTotalCount > 0) {
                    Text(
                        text = stringResource(R.string.swipe_loading_metadata, uiState.syncLoadedCount, uiState.syncTotalCount),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    WavyLoadingBar(
                        progress = { (uiState.syncLoadedCount.toFloat() / uiState.syncTotalCount).coerceIn(0f, 1f) },
                        modifier = Modifier.width(200.dp)
                    )
                }
            }
        } else if (uiState.error != null && uiState.assets.isEmpty()) {
            ErrorView(error = uiState.error) {
                viewModel.retryLoading()
            }
        } else if (uiState.currentIndex < uiState.assets.size) {
            val currentIndex = uiState.currentIndex
            val assets = uiState.assets

            val isBulk = uiState.isBulkDeleteMode || uiState.isBulkKeepMode
            val mainIndex = uiState.bulkLastIndex ?: currentIndex
            var undoneAssetId by remember { mutableStateOf<String?>(null) }
            var heldNextIndex by remember { mutableIntStateOf(-1) }
            val nextUnprocessedIndex = if (isBulk) {
                val candidate = (uiState.bulkLastIndex ?: currentIndex) + 1
                if (candidate < assets.size) candidate else -1
            } else if (undoneAssetId == assets[mainIndex].id) {
                // Keep the old background card until the restored card has settled.
                heldNextIndex
            } else {
                viewModel.getNextUnprocessedIndex(uiState)
            }

            val visibleIndices = listOfNotNull(
                mainIndex,
                nextUnprocessedIndex.takeIf { it != -1 && it != mainIndex }
            ).distinct().reversed()

            var topCardOffsetX by remember(mainIndex) { mutableFloatStateOf(0f) }

            visibleIndices.forEach { index ->
                val asset = assets[index]
                val isNextCard = index > mainIndex
                key(asset.id) {
                    SwipeCard(
                        asset = asset,
                        isNext = isNextCard,
                        isFullscreenOpen = uiState.isFullscreenMode,
                        enterFromBelow = asset.id == undoneAssetId,
                        onEnterFinished = { undoneAssetId = null },
                        providedPlayer = if (!isNextCard && !uiState.isFullscreenMode) sharedPlayer else null,
                        isMuted = uiState.isMuted,
                        topCardSwipeOffset = if (isNextCard) topCardOffsetX else 0f,
                        controlsHidden = controlsHidden,
                        onControlsHiddenChange = { controlsHidden = it },
                        config = SwipeCardConfig(
                            baseUrl = uiState.baseUrl,
                            playbackBehavior = uiState.playbackBehavior,
                            fullscreenButtonPosition = uiState.fullscreenButtonPosition,
                            immichButtonPosition = uiState.immichButtonPosition,
                            rotationButtonPosition = uiState.rotationButtonPosition,
                            muteButtonPosition = uiState.muteButtonPosition,
                            downloadButtonPosition = uiState.downloadButtonPosition,
                            shareButtonPosition = uiState.shareButtonPosition,
                            infoButtonPosition = uiState.infoButtonPosition,
                            fullSizeButtonPosition = uiState.fullSizeButtonPosition,
                            peopleButtonPosition = uiState.peopleButtonPosition,
                            buttonStackOrientation = uiState.buttonStackOrientation,
                            buttonStackStyle = uiState.buttonStackStyle,
                            showFullscreenButton = uiState.showFullscreenButton,
                            showImmichButton = uiState.showImmichButton,
                            immichOpenMode = uiState.immichOpenMode,
                            immichLongPressWeb = uiState.immichLongPressWeb,
                            showRotationButton = uiState.showRotationButton,
                            showMuteButton = uiState.showMuteButton,
                            showDownloadButton = uiState.showDownloadButton,
                            showShareButton = uiState.showShareButton,
                            showInfoButton = uiState.showInfoButton,
                            showFullSizeButton = uiState.showFullSizeButton,
                            showPeopleButton = uiState.showPeopleButton,
                            tapToSwipeEnabled = uiState.tapToSwipeEnabled,
                            swipeLeftAction = uiState.swipeLeftAction,
                            swipeRightAction = uiState.swipeRightAction,
                            swipeUpAction = uiState.swipeUpAction,
                            swipeDownAction = uiState.swipeDownAction,
                            canUndo = !isBulk && uiState.history.isNotEmpty(),
                            showSizeIndicator = (uiState.sortOrder == SortOrder.SIZE_DESC) || (uiState.sortOrder == SortOrder.SIZE_ASC),
                            rotationAngle = uiState.getRotation(asset.id),
                            isFullSize = uiState.isFullResolution && !isNextCard && asset.supportsFullResolution,
                            showAlbums = uiState.albumId != Album.VIRTUAL_ORPHANS_ID
                        ),
                        actions = SwipeCardActions(
                            onSwipe = { viewModel.performSwipeAction(it) },
                            onUndo = {
                                undoneAssetId = uiState.history.lastOrNull()
                                heldNextIndex = nextUnprocessedIndex
                                viewModel.undo()
                            },
                            onRotateAsset = {
                                if (asset.isEdited) {
                                    Toast.makeText(context, R.string.swipe_rotate_edited_warning, Toast.LENGTH_LONG).show()
                                } else {
                                    viewModel.rotateCurrentAsset()
                                }
                            },
                            onDoubleTap = {
                                if (uiState.doubleTapEnabled) {
                                    when (uiState.doubleTapAction) {
                                        DoubleTapAction.FULLSCREEN -> viewModel.toggleFullscreen(true)
                                        DoubleTapAction.FAVORITE -> viewModel.toggleFavorite()
                                    }
                                }
                            },
                            onOpenFullscreen = { viewModel.toggleFullscreen(true) },
                            onDownload = { viewModel.downloadAsset(it) },
                            onShare = { viewModel.shareAsset(it) },
                            onToggleMute = { viewModel.toggleMute() },
                            onToggleFullSize = { viewModel.toggleFullResolution() },
                            loadAlbumNames = { viewModel.loadAlbumNames(it) },
                            saveDescription = { id, text -> viewModel.saveDescription(id, text) },
                            onRate = { rating ->
                                viewModel.rateCurrentAsset(rating) { success, stars, missingPermission ->
                                    Toast.makeText(context, ratingResultMessage(success, stars, missingPermission), Toast.LENGTH_SHORT).show()
                                }
                            },
                            onEditPeople = { viewModel.openPeopleDialog() },
                            onSwipeOffsetChanged = { offset ->
                                if (!isNextCard) {
                                    topCardOffsetX = offset
                                    onTopCardSwipeOffsetChanged(offset)
                                }
                            },
                            onAlbumDrag = { pointer ->
                                if (pointer == null) {
                                    albumDrop.end()
                                } else {
                                    // Read now: a card's gesture handler outlives the state this lambda was built with.
                                    val isRating = viewModel.uiState.value.swipeDownAction == SwipeAction.RATING
                                    if (!albumDrop.isActive && !isRating) viewModel.loadAlbumsForAddToAlbum()
                                    albumDrop.move(pointer)
                                }
                            },
                            onAlbumDrop = {
                                val target = albumDrop.hoveredId
                                albumDrop.end()
                                val state = viewModel.uiState.value
                                val album = state.albumsForAddToAlbum.firstOrNull { it.id == target }
                                val rating = target?.toIntOrNull()
                                when {
                                    state.swipeDownAction == SwipeAction.RATING -> {
                                        if (rating != null) {
                                            viewModel.rateCurrentAsset(rating) { success, stars, missingPermission ->
                                                Toast.makeText(context, ratingResultMessage(success, stars, missingPermission), Toast.LENGTH_SHORT).show()
                                            }
                                            viewModel.performSwipeAction(SwipeAction.KEEP)
                                        }
                                        rating != null
                                    }
                                    target == AlbumDropMoreId -> {
                                        viewModel.openAddToAlbumDialog()
                                        false
                                    }
                                    album == null -> false
                                    else -> {
                                        viewModel.addCurrentAssetToAlbum(album) { success, albumName, missingPermission ->
                                            Toast.makeText(context, albumResultMessage(success, albumName, missingPermission), Toast.LENGTH_SHORT).show()
                                        }
                                        viewModel.performSwipeAction(SwipeAction.KEEP)
                                        true
                                    }
                                }
                            }
                        )
                    )
                }
            }
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(24.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Celebration,
                    contentDescription = null,
                    modifier = Modifier.size(80.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.swipe_congratulations),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(32.dp))
                Button(
                    onClick = { viewModel.toggleSummary(true) },
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 32.dp, vertical = 12.dp)
                ) {
                    Icon(Icons.Default.Sync, contentDescription = null)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.swipe_sync_changes),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
