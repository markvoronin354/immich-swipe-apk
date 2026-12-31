package com.markvoronin.immichswipe.feature.swipe.components

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.media3.exoplayer.ExoPlayer
import com.markvoronin.immichswipe.R
import com.markvoronin.immichswipe.core.SortOrder
import com.markvoronin.immichswipe.core.SwipeAction
import com.markvoronin.immichswipe.feature.people.PeopleDialog
import com.markvoronin.immichswipe.feature.swipe.SwipeUiState
import com.markvoronin.immichswipe.feature.swipe.SwipeViewModel
import com.markvoronin.immichswipe.feature.swipe.utils.supportsFullResolution

@Composable
fun SwipeScreenDialogs(
    uiState: SwipeUiState,
    viewModel: SwipeViewModel,
    sharedPlayer: ExoPlayer,
    summaryTransition: SummaryTransition,
    cardBounds: () -> Rect? = { null }
) {
    val context = LocalContext.current

    // A sync clears its photos at the same moment it closes the popup, which keeps showing them while it shrinks away.
    var summaryState by remember { mutableStateOf(uiState) }
    if (uiState.showSummary) summaryState = uiState
    if (uiState.showSummary || summaryTransition.isPresent) {
        SummaryDialog(
            uiState = summaryState,
            isOpen = uiState.showSummary,
            transition = summaryTransition,
            onDismiss = { viewModel.toggleSummary(false) },
            onApply = { viewModel.applyChanges() },
            onUndoDecision = { viewModel.undoSpecificDecision(it) },
            onAnimationFinished = { viewModel.onSummaryAnimationFinished() }
        )
    }

    if (uiState.isFullscreenMode && uiState.currentAsset != null) {
        val currentAsset = uiState.currentAsset!!
        val nextUnprocessedIndex = viewModel.getNextUnprocessedIndex(uiState)
        val nextAsset = if (nextUnprocessedIndex != -1 && nextUnprocessedIndex < uiState.assets.size) {
            uiState.assets[nextUnprocessedIndex]
        } else null

        FullscreenViewer(
            asset = currentAsset,
            nextAsset = nextAsset,
            isFavorite = uiState.isFavorite(currentAsset.id),
            isNextFavorite = nextAsset?.let { uiState.isFavorite(it.id) } ?: false,
            onSwipe = { viewModel.performSwipeAction(it, currentAsset.id) },
            onUndo = { viewModel.undo() },
            onToggleFavorite = { viewModel.toggleFavorite() },
            onToggleFavoriteNext = { nextAsset?.let { viewModel.toggleFavoriteFor(it.id) } },
            onClose = { viewModel.toggleFullscreen(false) },
            tapToSwipeEnabled = uiState.tapToSwipeEnabled,
            swipeLeftAction = uiState.swipeLeftAction,
            swipeRightAction = uiState.swipeRightAction,
            swipeDownAction = uiState.swipeDownAction,
            swipeDownUsesAction = uiState.fullscreenSwipeDownUsesAction,
            providedPlayer = sharedPlayer,
            showSizeIndicator = uiState.sortOrder == SortOrder.SIZE_DESC || uiState.sortOrder == SortOrder.SIZE_ASC,
            ownerName = uiState.otherOwnerName(currentAsset),
            isMuted = uiState.isMuted,
            onToggleMute = { viewModel.toggleMute() },
            showMuteButton = true, // Mute button is always shown in fullscreen for videos
            rotation = uiState.getRotation(currentAsset.id),
            baseUrl = uiState.baseUrl,
            isFullSize = uiState.isFullResolution && currentAsset.supportsFullResolution,
            onToggleFullSize = { viewModel.toggleFullResolution() },
            isFullSizeLocked = uiState.staysFullResolution,
            onToggleFullSizeLock = { viewModel.toggleFullResolutionLock() },
            showButtonLabels = uiState.showToolbarLabels,
            loadAlbumNames = { viewModel.loadAlbumNames(it) },
            canUndo = uiState.history.isNotEmpty(),
            cardBounds = cardBounds,
        )
    }

    if (uiState.showSuccessAnimation) {
        SuccessAnimationOverlay()
    }

    if (uiState.showResetConfirmation) {
        ResetConfirmationDialog(
            onDismiss = { viewModel.toggleResetConfirmation(false) },
            onConfirm = { viewModel.resetAlbumDecisions() }
        )
    }

    if (uiState.isBulkDeleteMode || uiState.isBulkKeepMode) {
        val isDelete = uiState.isBulkDeleteMode
        SwipeBulkOverlay(
            isDelete = isDelete,
            selectionCount = uiState.bulkSelection.size,
            onDismiss = { viewModel.exitBulkMode() }
        )
    }

    if (uiState.showRatingDialog) {
        val resultMessage = rememberRatingMessage()
        RatingDialog(
            onRate = { rating ->
                viewModel.rateCurrentAsset(rating) { success, stars, missingPermission ->
                    viewModel.dismissRatingDialog()
                    Toast.makeText(context, resultMessage(success, stars, missingPermission), Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { viewModel.dismissRatingDialog() }
        )
    }

    if (uiState.showPeopleDialog) {
        uiState.currentAsset?.let { asset ->
            PeopleDialog(
                assetId = asset.id,
                baseUrl = uiState.baseUrl,
                onDismiss = { viewModel.dismissPeopleDialog() }
            )
        }
    }

    if (uiState.showAddToAlbumDialog) {
        val resultMessage = rememberAddToAlbumMessage()
        val removeFailureMessage = rememberRemoveFromAlbumMessage()
        val lockSuccessMessage = stringResource(R.string.add_to_album_lock_success)
        val archiveSuccessMessage = stringResource(R.string.add_to_album_archive_success)
        val swipeActions = listOf(uiState.swipeLeftAction, uiState.swipeRightAction, uiState.swipeUpAction, uiState.swipeDownAction)

        AddToAlbumDialog(
            albums = uiState.albumsForAddToAlbum,
            isLoading = uiState.isFetchingAlbumsForDialog,
            showLockButton = uiState.showLockButton || SwipeAction.LOCK in swipeActions,
            showArchiveButton = uiState.showArchiveButton || SwipeAction.ARCHIVE in swipeActions,
            baseUrl = uiState.baseUrl,
            selectedAlbumIds = uiState.albumIdsContainingAsset,
            busyAlbumIds = uiState.albumIdsInFlight,
            isMembershipLoading = uiState.isLoadingAlbumMembership,
            // Tapping an album adds the photo, or removes it from an album that holds it. The dialog stays
            // open until Done, and the ticks already show what worked, so only a failure needs a message.
            onAlbumSelect = { targetAlbum ->
                viewModel.toggleAssetInAlbum(targetAlbum) { success, albumName, removed, missingPermission ->
                    if (!success) {
                        val message = if (removed) removeFailureMessage(albumName, missingPermission)
                        else resultMessage(false, albumName, missingPermission)
                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onCreateAlbum = { newAlbumName ->
                // The picker stays open with the new album ticked, so only a failure needs a message.
                viewModel.createAlbumWithCurrentAsset(newAlbumName) { success, albumName, missingPermission ->
                    if (!success) {
                        Toast.makeText(context, resultMessage(false, albumName, missingPermission), Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onLockSelect = {
                viewModel.toggleLock()
                viewModel.dismissAddToAlbumDialog()
                Toast.makeText(context, lockSuccessMessage, Toast.LENGTH_SHORT).show()
            },
            onArchiveSelect = {
                viewModel.toggleArchive()
                viewModel.dismissAddToAlbumDialog()
                Toast.makeText(context, archiveSuccessMessage, Toast.LENGTH_SHORT).show()
            },
            onDismiss = { viewModel.dismissAddToAlbumDialog() }
        )
    }
}
