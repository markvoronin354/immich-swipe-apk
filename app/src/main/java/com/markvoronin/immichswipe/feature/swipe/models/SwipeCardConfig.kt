package com.markvoronin.immichswipe.feature.swipe.models

import androidx.compose.ui.geometry.Offset
import com.markvoronin.immichswipe.core.ActionButtonSize
import com.markvoronin.immichswipe.core.ButtonStackOrientation
import com.markvoronin.immichswipe.core.ButtonStackStyle
import com.markvoronin.immichswipe.core.IconPosition
import com.markvoronin.immichswipe.core.ImmichOpenMode
import com.markvoronin.immichswipe.core.PlaybackBehavior
import com.markvoronin.immichswipe.core.SwipeAction
import com.markvoronin.immichswipe.domain.model.Asset

data class SwipeCardConfig(
    val baseUrl: String = "",
    val playbackBehavior: PlaybackBehavior,
    val fullscreenButtonPosition: IconPosition,
    val immichButtonPosition: IconPosition,
    val rotationButtonPosition: IconPosition,
    val muteButtonPosition: IconPosition,
    val downloadButtonPosition: IconPosition = IconPosition.TOP_LEFT,
    val shareButtonPosition: IconPosition = IconPosition.TOP_RIGHT,
    val infoButtonPosition: IconPosition = IconPosition.BOTTOM_LEFT,
    val fullSizeButtonPosition: IconPosition = IconPosition.BOTTOM_LEFT,
    val peopleButtonPosition: IconPosition = IconPosition.TOP_LEFT,
    val buttonStackOrientation: ButtonStackOrientation = ButtonStackOrientation.VERTICAL,
    val buttonStackStyle: ButtonStackStyle = ButtonStackStyle.CONNECTED,
    val actionButtonSize: Int = ActionButtonSize.DEFAULT,
    val showFullscreenButton: Boolean = true,
    val showImmichButton: Boolean = false,
    val showRotationButton: Boolean = true,
    val showMuteButton: Boolean = true,
    val showDownloadButton: Boolean = false,
    val showShareButton: Boolean = false,
    val showInfoButton: Boolean = false,
    val showFullSizeButton: Boolean = false,
    val showPeopleButton: Boolean = false,
    val immichOpenMode: ImmichOpenMode = ImmichOpenMode.APP,
    val immichLongPressWeb: Boolean = true,
    val tapToSwipeEnabled: Boolean = false,
    val swipeLeftAction: SwipeAction = SwipeAction.DELETE,
    val swipeRightAction: SwipeAction = SwipeAction.KEEP,
    val swipeUpAction: SwipeAction = SwipeAction.DETAILS,
    val swipeDownAction: SwipeAction = SwipeAction.UNDO,
    val canUndo: Boolean = false,
    val showSizeIndicator: Boolean = false,
    // Whose photo it is, for one of another account.
    val ownerName: String? = null,
    val rotationAngle: Int = 0,
    val isFullSize: Boolean = false,
    // Whether full resolution stays on for the next photos.
    val isFullSizeLocked: Boolean = false,
    // Off in Orphans, where no photo is in an album, so the details panel has nothing to list.
    val showAlbums: Boolean = true
)

data class SwipeCardActions(
    val onSwipe: (SwipeAction) -> Unit,
    val onUndo: () -> Unit = {},
    val onRotateAsset: () -> Unit = {},
    val onDoubleTap: () -> Unit,
    val onOpenFullscreen: () -> Unit,
    val onDownload: (Asset) -> Unit = {},
    val onShare: (Asset) -> Unit = {},
    val onToggleMute: () -> Unit = {},
    val onToggleFullSize: () -> Unit = {},
    val onToggleFullSizeLock: () -> Unit = {},
    val onFullSizeFailed: () -> Unit = {},
    val loadAlbumNames: suspend (String) -> List<String> = { emptyList() },
    val saveDescription: suspend (String, String) -> Boolean = { _, _ -> false },
    // Sets the star rating of the current asset, from the details panel.
    val onRate: (Int) -> Unit = {},
    // Opens the people editor for the current asset from the details panel; null leaves the row out.
    val onEditPeople: (() -> Unit)? = null,
    val onSwipeOffsetChanged: (Float) -> Unit = {},
    // The finger's place on the card while it is dragged over the album strip; null once the drag leaves the strip.
    val onAlbumDrag: (Offset?) -> Unit = {},
    // True when the card was released over an album, and so is gone.
    val onAlbumDrop: () -> Boolean = { false }
)
