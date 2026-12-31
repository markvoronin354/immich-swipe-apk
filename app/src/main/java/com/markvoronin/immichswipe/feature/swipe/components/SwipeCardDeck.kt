package com.markvoronin.immichswipe.feature.swipe.components

import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.media3.exoplayer.ExoPlayer
import com.markvoronin.immichswipe.R
import com.markvoronin.immichswipe.core.CornerButtonVisibility
import com.markvoronin.immichswipe.core.DoubleTapAction
import com.markvoronin.immichswipe.core.SwipeAction
import com.markvoronin.immichswipe.core.SortOrder
import com.markvoronin.immichswipe.domain.model.Album
import com.markvoronin.immichswipe.domain.model.Asset
import com.markvoronin.immichswipe.feature.common.SolidShapeLoadingIndicator
import com.markvoronin.immichswipe.feature.common.WavyLoadingBar
import com.markvoronin.immichswipe.feature.home.components.ErrorView
import com.markvoronin.immichswipe.feature.swipe.SwipeDecision
import com.markvoronin.immichswipe.feature.swipe.SwipeUiState
import com.markvoronin.immichswipe.feature.swipe.SwipeViewModel
import com.markvoronin.immichswipe.feature.swipe.models.SwipeCardActions
import com.markvoronin.immichswipe.feature.swipe.models.SwipeCardConfig
import com.markvoronin.immichswipe.feature.swipe.utils.supportsFullResolution
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.milliseconds

// How long a fade to a new card waits for its photo, so that they appear together.
private val PhotoWait = 400.milliseconds

@Composable
internal fun SwipeCardDeck(
    uiState: SwipeUiState,
    viewModel: SwipeViewModel,
    sharedPlayer: ExoPlayer,
    albumDrop: AlbumDropState,
    summaryTransition: SummaryTransition,
    modifier: Modifier = Modifier,
    onTopCardSwipeOffsetChanged: (Float) -> Unit = {}
) {
    // A screen reader can't reach hidden buttons, so they stay with one on.
    val autoHideButtons = uiState.buttonVisibility == CornerButtonVisibility.HIDDEN && !isTouchExplorationOn()
    val controls = rememberCardControls(autoHideButtons)
    val context = LocalContext.current
    val albumResultMessage = rememberAddToAlbumMessage()
    val ratingResultMessage = rememberRatingMessage()

    // The cards fade in when they take the loader's place, but not when they were there from the start.
    val isLoadingCards = uiState.isLoading && uiState.assets.isEmpty()
    val hasCards = uiState.currentIndex < uiState.assets.size
    val motionScheme = MaterialTheme.motionScheme
    val entrance = remember { Animatable(if (isLoadingCards) 0f else 1f) }
    val shownPhotos = remember { mutableStateSetOf<String>() }
    LaunchedEffect(isLoadingCards) {
        if (isLoadingCards) {
            shownPhotos.clear()
            entrance.snapTo(0f)
        } else if (entrance.value < 1f) {
            uiState.currentAsset?.let { first -> withTimeoutOrNull(PhotoWait) { snapshotFlow { first.id in shownPhotos }.first { it } } }
            // The cards' first frame is their slowest: starting after it keeps the beginning visible.
            withFrameNanos { }
            entrance.animateTo(1f, motionScheme.slowEffectsSpec())
        }
    }

    Box(
        modifier = modifier
            .reportTouches(controls)
            .fadedTo { if (hasCards) entrance.value else 1f },
        contentAlignment = Alignment.Center
    ) {
        if (isLoadingCards) {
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

            // Sorted another way, the deck starts from another photo: the old top card stays over the new one and fades out.
            val top = assets[mainIndex]
            val resort = remember { ResortFade() }
            resort.update(top, assets, uiState.decisions, canFade = !isBulk && undoneAssetId != top.id)
            val outgoing = resort.outgoing
            LaunchedEffect(outgoing) {
                if (outgoing == null) return@LaunchedEffect
                withTimeoutOrNull(PhotoWait) { snapshotFlow { top.id in shownPhotos }.first { it } }
                withFrameNanos { }
                outgoing.alpha.animateTo(0f, motionScheme.slowEffectsSpec())
                resort.outgoing = null
            }

            val cards = visibleIndices.map { assets[it] to (it > mainIndex) }.filter { (asset, _) -> asset.id != outgoing?.asset?.id } +
                listOfNotNull(outgoing?.let { it.asset to false })
            cards.forEach { (asset, isNextCard) ->
                val isOutgoing = asset.id == outgoing?.asset?.id
                key(asset.id) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (isOutgoing) Modifier.fadedTo { outgoing.alpha.value }.ignoreTouches() else Modifier)
                    ) {
                        SwipeCard(
                            asset = asset,
                            isNext = isNextCard,
                            // Gives up the player to the new top card, as it does to the fullscreen viewer.
                            isFullscreenOpen = uiState.isFullscreenMode || isOutgoing,
                            enterFromBelow = asset.id == undoneAssetId,
                            onEnterFinished = { undoneAssetId = null },
                            onPhotoShown = { shownPhotos += asset.id },
                            providedPlayer = if (!isNextCard && !isOutgoing && !uiState.isFullscreenMode) sharedPlayer else null,
                            isMuted = uiState.isMuted,
                            topCardSwipeOffset = if (isNextCard) topCardOffsetX else 0f,
                            controls = controls,
                            autoHideButtons = autoHideButtons,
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
                                actionButtonSize = uiState.actionButtonSize,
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
                                ownerName = uiState.otherOwnerName(asset),
                                rotationAngle = uiState.getRotation(asset.id),
                                isFullSize = uiState.isFullResolution && !isNextCard && asset.supportsFullResolution,
                                isFullSizeLocked = uiState.staysFullResolution,
                                showAlbums = uiState.albumId != Album.VIRTUAL_ORPHANS_ID
                            ),
                            actions = SwipeCardActions(
                                onSwipe = { viewModel.performSwipeAction(it, asset.id) },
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
                                onToggleFullSizeLock = { viewModel.toggleFullResolutionLock() },
                                onFullSizeFailed = { viewModel.onFullResolutionFailed() },
                                loadAlbumNames = { viewModel.loadAlbumNames(it) },
                                saveDescription = { id, text -> viewModel.saveDescription(id, text) },
                                onRate = { rating ->
                                    viewModel.rateCurrentAsset(rating) { success, stars, missingPermission ->
                                        Toast.makeText(context, ratingResultMessage(success, stars, missingPermission), Toast.LENGTH_SHORT).show()
                                    }
                                },
                                // The people in a photo are its owner's.
                                onEditPeople = if (uiState.otherOwnerName(asset) == null) {
                                    { viewModel.openPeopleDialog() }
                                } else null,
                                onSwipeOffsetChanged = { offset ->
                                    if (!isNextCard && !isOutgoing) {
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
                                            val isAdding = viewModel.addCurrentAssetToAlbum(album) { success, albumName, missingPermission ->
                                                Toast.makeText(context, albumResultMessage(success, albumName, missingPermission), Toast.LENGTH_SHORT).show()
                                            }
                                            if (isAdding) viewModel.performSwipeAction(SwipeAction.KEEP)
                                            isAdding
                                        }
                                    }
                                }
                            )
                        )
                    }
                }
            }
        } else {
            AlbumFinishedView(
                uiState = uiState,
                onShown = { viewModel.onFinishedAlbumShown() },
                onSyncClick = {
                    summaryTransition.startFrom(summaryTransition.syncButton)
                    viewModel.toggleSummary(true)
                },
                syncButtonModifier = Modifier.summarySource(summaryTransition, summaryTransition.syncButton)
            )
        }
    }
}

/** Fades the cards as one. Unlike a translucent graphicsLayer, it doesn't cut their shadows, or a card dragged out of the deck. */
private fun Modifier.fadedTo(alpha: () -> Float): Modifier = drawWithContent {
    val strength = alpha().coerceIn(0f, 1f)
    if (strength == 1f) {
        drawContent()
    } else if (strength > 0f) {
        drawIntoCanvas { canvas ->
            canvas.saveLayer(size.toRect().inflate(size.maxDimension), Paint().apply { this.alpha = strength })
            drawContent()
            canvas.restore()
        }
    }
}

/** Lets no touch through to the content, or to what is behind it. */
private fun Modifier.ignoreTouches(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
    }
}

/** Notices when a new order, rather than a swipe, an undo or a jump, puts another photo on top of the deck. */
private class ResortFade {
    class Outgoing(val asset: Asset) {
        val alpha = Animatable(1f)
    }

    /** The card that was on top before, while it fades out. */
    var outgoing by mutableStateOf<Outgoing?>(null)

    private var top: Asset? = null
    private var assets: List<Asset> = emptyList()
    private var decisions: Map<String, SwipeDecision> = emptyMap()

    fun update(top: Asset, assets: List<Asset>, decisions: Map<String, SwipeDecision>, canFade: Boolean) {
        val old = this.top
        if (old != null && old.id != top.id) {
            // A swipe leaves a decision on the old card, and the list as it was.
            val isResorted = assets !== this.assets && decisions[old.id] == this.decisions[old.id]
            outgoing = if (canFade && isResorted) Outgoing(old) else null
        }
        this.top = top
        this.assets = assets
        this.decisions = decisions
    }
}
