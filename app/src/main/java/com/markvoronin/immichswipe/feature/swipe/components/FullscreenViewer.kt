package com.markvoronin.immichswipe.feature.swipe.components


import android.annotation.SuppressLint
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.foundation.gestures.GestureCancellationException
import androidx.compose.foundation.gestures.PressGestureScope
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import coil3.compose.SubcomposeAsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.markvoronin.immichswipe.R
import com.markvoronin.immichswipe.applyDefaultOrientation
import com.markvoronin.immichswipe.core.AppLogger
import com.markvoronin.immichswipe.core.SwipeAction
import com.markvoronin.immichswipe.domain.model.Asset
import com.markvoronin.immichswipe.feature.common.WavyLoadingIndicator
import com.markvoronin.immichswipe.feature.duplicates.components.RoundRectClip
import com.markvoronin.immichswipe.feature.duplicates.components.fitRect
import com.markvoronin.immichswipe.feature.duplicates.components.rectAround
import com.markvoronin.immichswipe.feature.duplicates.components.withoutBounce
import com.markvoronin.immichswipe.feature.swipe.utils.hapticType
import com.markvoronin.immichswipe.feature.swipe.utils.indicatorColor
import com.markvoronin.immichswipe.feature.swipe.utils.indicatorLabelRes
import com.markvoronin.immichswipe.feature.swipe.utils.findActivity
import com.markvoronin.immichswipe.feature.swipe.utils.formatSize
import com.markvoronin.immichswipe.feature.swipe.utils.parseDurationMs
import com.markvoronin.immichswipe.feature.swipe.utils.fullResolutionRequest
import com.markvoronin.immichswipe.feature.swipe.utils.rotateLayout
import com.markvoronin.immichswipe.feature.swipe.utils.supportsFullResolution
import com.markvoronin.immichswipe.feature.swipe.utils.tiltFactor
import com.markvoronin.immichswipe.ui.theme.photoCardColor
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

/** Keeps the KEEP/DELETE badge and the owner's name below the top bar, which spans 40dp to 104dp from the top. */
private val FullscreenBadgeTopPadding = 110.dp

/** A photo's file size and, for a live photo, its LIVE pill, centred above the bottom toolbar; a video shows its size in its own controls. */
@Composable
private fun PhotoPills(
    visible: Boolean,
    sizeInBytes: Long?,
    onLiveClick: (() -> Unit)?,
    isLandscape: Boolean,
    backdrop: Backdrop,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(MaterialTheme.motionScheme.slowEffectsSpec()),
        exit = fadeOut(MaterialTheme.motionScheme.slowEffectsSpec()),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(bottom = previewToolbarBottom(isLandscape) + PreviewToolbarHeight + PreviewToolbarGap),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (onLiveClick != null) LivePhotoPill(backdrop, onClick = onLiveClick)
            if (sizeInBytes != null) GlassPill(text = formatSize(sizeInBytes), backdrop = backdrop)
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun FullscreenViewer(
    asset: Asset,
    nextAsset: Asset? = null,
    isFavorite: Boolean,
    isNextFavorite: Boolean = false,
    onSwipe: (SwipeAction) -> Unit,
    onUndo: () -> Unit,
    onToggleFavorite: () -> Unit = {},
    onToggleFavoriteNext: () -> Unit = {},
    onClose: () -> Unit,
    tapToSwipeEnabled: Boolean = false,
    swipeLeftAction: SwipeAction = SwipeAction.DELETE,
    swipeRightAction: SwipeAction = SwipeAction.KEEP,
    swipeDownAction: SwipeAction = SwipeAction.UNDO,
    // Off, a swipe down closes the viewer; on, it does what the swipe down action does on the card.
    swipeDownUsesAction: Boolean = false,
    providedPlayer: ExoPlayer? = null,
    showSizeIndicator: Boolean = false,
    // Whose photo it is, for one of another account.
    ownerName: String? = null,
    isMuted: Boolean = false,
    onToggleMute: () -> Unit = {},
    showMuteButton: Boolean = true,
    rotation: Int = 0,
    baseUrl: String = "",
    isFullSize: Boolean = false,
    onToggleFullSize: () -> Unit = {},
    isFullSizeLocked: Boolean = false,
    onToggleFullSizeLock: () -> Unit = {},
    showButtonLabels: Boolean = true,
    loadAlbumNames: suspend (String) -> List<String> = { emptyList() },
    canUndo: Boolean = true,
    // The swipe card's bounds on screen, for the media to grow from and shrink back into.
    cardBounds: () -> Rect? = { null },
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val scope = rememberCoroutineScope()
    val motionScheme = MaterialTheme.motionScheme

    var isHoldingByPress by remember(asset.id) { mutableStateOf(false) }
    var wasHoldDetected by remember(asset.id) { mutableStateOf(false) }
    val currentIsHolding by rememberUpdatedState(isHoldingByPress || wasHoldDetected)
    var pausedByHoldState by remember(asset.id) { mutableStateOf(false) }
    var ignoreNextTap by remember { mutableStateOf(false) }
    var isZoomedIn by remember(asset.id) { mutableStateOf(false) }
    var isFullSizeLoaded by remember(asset.id, isFullSize) { mutableStateOf(false) }

    val swipeY = remember { Animatable(0f) }
    val swipeX = remember { Animatable(0f) }
    // From where the finger took hold of the media. Only changes while it is upright, so catching it mid-flight doesn't flip it.
    var tilt by remember { mutableFloatStateOf(1f) }

    val currentOnSwipe by rememberUpdatedState(onSwipe)

    val currentSwipeLeft by rememberUpdatedState(swipeLeftAction)
    val currentSwipeRight by rememberUpdatedState(swipeRightAction)

    // Another swipe is ignored until the media is gone: it would catch it and lose the first one.
    var isFlying by remember { mutableStateOf(false) }

    // The other axis goes back to the middle, as a pull towards closing also dims the next photo.
    suspend fun flyAway(
        along: Animatable<Float, AnimationVector1D>,
        across: Animatable<Float, AnimationVector1D>,
        target: Float,
        velocity: Float
    ) {
        isFlying = true
        try {
            val flight = flightSpec(along.value, target, velocity)
            coroutineScope {
                launch { across.animateTo(0f, tween(flight.durationMillis)) }
                along.animateTo(target, flight)
            }
        } finally {
            isFlying = false
        }
    }

    // A tap has no speed of its own, so without a [velocity] the media leaves quickly.
    fun performSwipe(toRight: Boolean, velocity: Float = if (toRight) MaxLaunchSpeed else -MaxLaunchSpeed) {
        scope.launch {
            if (currentIsHolding || isFlying) return@launch
            // Swiped by a tap rather than a drag.
            if (swipeX.value == 0f) tilt = 1f
            val targetX = if (toRight) 2000f else -2000f
            // Taken before the flight, so the swipe stays with the photo it started on.
            val onSwiped = currentOnSwipe
            flyAway(swipeX, swipeY, targetX, velocity)
            onSwiped(if (toRight) currentSwipeRight else currentSwipeLeft)
            swipeX.snapTo(0f)
            swipeY.snapTo(0f)
        }
    }

    val currentSwipeDown by rememberUpdatedState(swipeDownAction)
    val currentSwipeDownUsesAction by rememberUpdatedState(swipeDownUsesAction)
    val currentCanUndo by rememberUpdatedState(canUndo)
    val currentOnUndo by rememberUpdatedState(onUndo)
    // Far enough that the media leaves the window.
    val currentWindowHeight by rememberUpdatedState(LocalWindowInfo.current.containerSize.height.toFloat())
    // While the restored photo rises after an undo, a new asset must not reset the offset it rises from.
    var isRisingFromUndo by remember { mutableStateOf(false) }

    fun performSwipeDown(velocity: Float) {
        scope.launch {
            if (currentIsHolding || isFlying) return@launch
            if (currentSwipeDown == SwipeAction.UNDO) {
                if (currentCanUndo) {
                    // Like the card's undo, the viewer stays open: this photo drops away and the restored one rises in from below.
                    flyAway(swipeY, swipeX, currentWindowHeight, velocity)
                    isRisingFromUndo = true
                    try {
                        currentOnUndo()
                        swipeX.snapTo(0f)
                        swipeY.animateTo(0f, motionScheme.defaultSpatialSpec())
                    } finally {
                        isRisingFromUndo = false
                    }
                } else {
                    launch { swipeX.animateTo(0f, motionScheme.fastSpatialSpec()) }
                    swipeY.animateTo(0f, motionScheme.fastSpatialSpec())
                }
            } else if (currentSwipeDown.isDropTarget) {
                // The viewer stays open: the album picker or rating dialog opens over the photo.
                currentOnSwipe(currentSwipeDown)
                launch { swipeX.animateTo(0f, motionScheme.fastSpatialSpec()) }
                swipeY.animateTo(0f, motionScheme.fastSpatialSpec())
            } else {
                val onSwiped = currentOnSwipe
                flyAway(swipeY, swipeX, currentWindowHeight, velocity)
                onSwiped(currentSwipeDown)
                swipeX.snapTo(0f)
                swipeY.snapTo(0f)
            }
        }
    }

    // 0 with the media in its swipe card, 1 open. Opening and every way of closing animate this one value.
    val presence = remember { Animatable(0f) }
    var isClosing by remember { mutableStateOf(false) }
    // Hiding the system bars shifts the swipe screen by the status bar's height, so they only hide while the media
    // covers it.
    var hideSystemBars by remember { mutableStateOf(false) }
    var mediaOrigin by remember { mutableStateOf<Offset?>(null) }
    val cardColor = photoCardColor()
    val cardCorner = cardPhotoCorner()
    LaunchedEffect(Unit) {
        presence.animateTo(1f, motionScheme.defaultSpatialSpec())
        hideSystemBars = true
    }
    fun close() {
        if (isClosing) return
        isClosing = true
        hideSystemBars = false
        scope.launch {
            val closeSpec = motionScheme.defaultSpatialSpec<Float>().withoutBounce()
            launch { swipeX.animateTo(0f, closeSpec) }
            launch { swipeY.animateTo(0f, closeSpec) }
            presence.animateTo(0f, closeSpec)
            onClose()
        }
    }

    var isVideoReady by remember(asset.id) { mutableStateOf(false) }
    var showLoadingIndicator by remember(asset.id, providedPlayer) {
        val isSameAsset = providedPlayer?.currentMediaItem?.mediaId == asset.id
        mutableStateOf(asset.type == "VIDEO" && !(isSameAsset && providedPlayer.playbackState == Player.STATE_READY))
    }
    LaunchedEffect(asset.id, isVideoReady) {
        AppLogger.d("Fullscreen", "Video readiness: ready=$isVideoReady, indicator=$showLoadingIndicator, asset=${asset.id}")
        if (isVideoReady) {
            showLoadingIndicator = false
        } else if (asset.type == "VIDEO") {
            // Delay showing the indicator to avoid flickering on fast transitions
            delay(500.milliseconds)
            if (!isVideoReady) {
                showLoadingIndicator = true
            }
        }
    }

    var controlsVisible by remember { mutableStateOf(true) }
    var infoAsset by remember { mutableStateOf<Asset?>(null) }
    var isLivePhotoPlaying by remember(asset.id) { mutableStateOf(false) }
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    
    val controlsOffset by animateDpAsState(
        targetValue = if (controlsVisible && isLandscape) 64.dp else 0.dp,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "ControlsShift"
    )

    val baseUrlClean = baseUrl.removeSuffix("/")

    val exoPlayer = providedPlayer // Use shared player exclusively for Fullscreen to avoid heavy instantiations

    LaunchedEffect(asset.id) {
        swipeX.snapTo(0f)
        if (!isRisingFromUndo) swipeY.snapTo(0f)
        val isSameAssetAndReady = (exoPlayer?.currentMediaItem?.mediaId == asset.id) && (exoPlayer.playbackState == Player.STATE_READY)
        if (!isSameAssetAndReady) {
            isVideoReady = false
            showLoadingIndicator = true
        }
    }

    LaunchedEffect(exoPlayer, isMuted) {
        exoPlayer?.volume = if (isMuted) 0f else 1f
    }

    var wasPlayingBeforeHold by remember(asset.id) { mutableStateOf(false) }

    LaunchedEffect(pausedByHoldState) {
        if (pausedByHoldState) {
            wasPlayingBeforeHold = exoPlayer?.playWhenReady == true
            exoPlayer?.pause()
        } else if (wasPlayingBeforeHold) {
            exoPlayer?.play()
        }
    }

    // Manage orientation for the lifetime of the FullscreenViewer
    DisposableEffect(Unit) {
        @SuppressLint("SourceLockedOrientationActivity")
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_USER
        onDispose {
            activity?.applyDefaultOrientation()
        }
    }

    DisposableEffect(exoPlayer, asset.id) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                val isSameAsset = exoPlayer?.currentMediaItem?.mediaId == asset.id
                if (isSameAsset) {
                    isVideoReady = true
                    showLoadingIndicator = false
                }
            }
            override fun onPlaybackStateChanged(state: Int) {
                val isSameAsset = exoPlayer?.currentMediaItem?.mediaId == asset.id
                AppLogger.d("Fullscreen", "Playback state changed: $state, asset=${asset.id}, same=$isSameAsset")
                if (state == Player.STATE_READY && isSameAsset) {
                    if (exoPlayer.videoSize.height == 0) {
                        isVideoReady = true
                    }
                    showLoadingIndicator = false
                } else if (state == Player.STATE_BUFFERING) {
                    if (isSameAsset) showLoadingIndicator = true
                } else if (state == Player.STATE_ENDED || state == Player.STATE_IDLE) {
                    showLoadingIndicator = false
                }
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                val isSameAsset = exoPlayer?.currentMediaItem?.mediaId == asset.id
                AppLogger.d("Fullscreen", "Is playing changed: $isPlaying, asset=${asset.id}, same=$isSameAsset")
                if (isPlaying && isSameAsset) {
                    showLoadingIndicator = false
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                AppLogger.e("Fullscreen", "Player error: ${error.message}", error)
                showLoadingIndicator = false
            }
        }

        exoPlayer?.addListener(listener)

        onDispose {
            exoPlayer?.removeListener(listener)
        }
    }

    // Shared by the photo and the video. With tap-to-swipe on, a tap near either edge swipes; anywhere else it toggles the
    // controls. Holding hides them (and pauses a video) until release.
    val onMediaTap: (Offset, IntSize) -> Unit = { offset, size ->
        if (!ignoreNextTap) {
            val width = size.width.toFloat()
            if (tapToSwipeEnabled && !isZoomedIn && (offset.x < width * 0.3f || offset.x > width * 0.7f)) {
                when {
                    offset.x < width * 0.3f -> performSwipe(false)
                    offset.x > width * 0.7f -> performSwipe(true)
                }
            } else {
                controlsVisible = !controlsVisible
            }
        }
        ignoreNextTap = false
    }
    val onMediaPress: suspend PressGestureScope.(Offset, IntSize) -> Unit = { offset, size ->
        ignoreNextTap = false
        wasHoldDetected = false
        val wasReleased = withTimeoutOrNull(500.milliseconds) {
            awaitRelease()
            true
        }
        if (wasReleased == true) {
            val width = size.width.toFloat()
            if (tapToSwipeEnabled && !isZoomedIn && (offset.x < width * 0.3f || offset.x > width * 0.7f)) {
                when {
                    offset.x < width * 0.3f -> {
                        performSwipe(false)
                        ignoreNextTap = true
                    }

                    offset.x > width * 0.7f -> {
                        performSwipe(true)
                        ignoreNextTap = true
                    }
                }
            }
        } else {
            ignoreNextTap = true
            isHoldingByPress = true
            wasHoldDetected = true
            if (asset.type == "VIDEO") {
                pausedByHoldState = true
            }
            try {
                awaitRelease()
                isHoldingByPress = false
                pausedByHoldState = false
                wasHoldDetected = false
            } catch (_: GestureCancellationException) {
                isHoldingByPress = false
            }
        }
    }
    val zoomAspectRatio = asset.exifInfo?.let {
        val baseAR = it.displayAspectRatio
        if (rotation % 180 != 0) 1f / baseAR else baseAR
    }

    Dialog(
        onDismissRequest = { close() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        val dialogView = LocalView.current
        // Read here rather than in the SideEffect, so a change recomposes and re-runs it.
        val barsHidden = hideSystemBars

        SideEffect {
            val window = (dialogView.parent as? DialogWindowProvider)?.window
            if (window != null) {
                // The media's own transition replaces the window fade and dim.
                window.setWindowAnimations(0)
                window.setDimAmount(0f)
                val insetsController = WindowCompat.getInsetsController(window, dialogView)
                insetsController.isAppearanceLightStatusBars = false
                if (barsHidden) {
                    insetsController.hide(WindowInsetsCompat.Type.systemBars())
                } else {
                    insetsController.show(WindowInsetsCompat.Type.systemBars())
                }
                insetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }

        // Dims as the media is pulled towards closing: up always, down unless pulling down is a swipe action.
        val closingPull = if (swipeDownUsesAction) -swipeY.value else abs(swipeY.value)
        val fadeAlpha = (1f - closingPull / 1000f).coerceIn(0f, 1f)
        // Live copies of the media for the glass buttons to refract; black is drawn first so empty pixels don't smear.
        val mediaBackdrop = rememberLayerBackdrop {
            drawRect(Color.Black)
            drawContent()
        }
        val nextMediaBackdrop = rememberLayerBackdrop {
            drawRect(Color.Black)
            drawContent()
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind { drawRect(Color.Black, alpha = fadeAlpha * presence.value.coerceIn(0f, 1f)) }
        ) {
            if (nextAsset != null) {
                // A pull that swipes, rather than closes or undoes, brings the next photo up like a sideways swipe does.
                val swipePull = if (swipeDownUsesAction && swipeDownAction != SwipeAction.UNDO && !swipeDownAction.isDropTarget) {
                    max(abs(swipeX.value), swipeY.value)
                } else {
                    abs(swipeX.value)
                }
                val swipeProgress = (swipePull / 500f).coerceIn(0f, 1f)
                val nextScale = 0.85f + (0.15f * swipeProgress)
                val nextAlpha = (0.6f + (0.4f * swipeProgress)) * fadeAlpha

                val nextPhotoRequest = remember(nextAsset.id, baseUrlClean, nextAsset.isGif) {
                    ImageRequest.Builder(context)
                        .data(
                            if (nextAsset.isGif) "$baseUrlClean/api/assets/${nextAsset.id}/original?edited=true"
                            else "$baseUrlClean/api/assets/${nextAsset.id}/thumbnail?format=WEBP&size=preview&edited=true"
                        )
                        .memoryCacheKey("${nextAsset.id}-preview")
                        .placeholderMemoryCacheKey("${nextAsset.id}-preview")
                        .crossfade(false)
                        .precision(Precision.INEXACT)
                        .build()
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = nextScale
                            scaleY = nextScale
                            // Hidden while the current media grows out of its card, so it doesn't ghost around it.
                            alpha = nextAlpha * when {
                                // Gone early in the flight back, so it doesn't ghost around the shrinking media.
                                isClosing -> ((presence.value - 0.6f) / 0.4f).coerceIn(0f, 1f)
                                presence.isRunning -> 0f
                                else -> 1f
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(modifier = Modifier.fillMaxSize().layerBackdrop(nextMediaBackdrop)) {
                        SubcomposeAsyncImage(
                            model = nextPhotoRequest,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                            error = {
                                AssetErrorView()
                            }
                        )

                        ViewerScrim(visible = controlsVisible && !isHoldingByPress && !wasHoldDetected)
                    }

                    if ((showSizeIndicator || nextAsset.isLivePhoto) && nextAsset.type != "VIDEO") {
                        PhotoPills(
                            visible = controlsVisible && !isHoldingByPress && !wasHoldDetected,
                            sizeInBytes = if (showSizeIndicator) nextAsset.exifInfo?.fileSizeInBytes ?: 0L else null,
                            onLiveClick = if (nextAsset.isLivePhoto) ({}) else null,
                            isLandscape = isLandscape,
                            backdrop = nextMediaBackdrop,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }

                    if (nextAsset.type == "VIDEO") {
                        // Same controls the video gets once it is current, so they don't pop in after the swipe.
                        VideoControls(
                            visible = controlsVisible && !isHoldingByPress && !wasHoldDetected,
                            isFullscreen = true,
                            isLandscape = isLandscape,
                            controlsOffset = controlsOffset,
                            backdrop = nextMediaBackdrop,
                            timeMs = 0L,
                            durationMs = parseDurationMs(nextAsset.duration),
                            showSize = showSizeIndicator,
                            fileSize = nextAsset.exifInfo?.fileSizeInBytes,
                            onSeek = {},
                            onSeekFinished = {},
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }

                    PreviewControls(
                        backdrop = nextMediaBackdrop.takeIf { nextAsset.type != "VIDEO" },
                        visible = controlsVisible && !isHoldingByPress && !wasHoldDetected,
                        isFavorite = isNextFavorite,
                        onToggleFavorite = onToggleFavoriteNext,
                        onClose = { close() },
                        onUndo = onUndo,
                        isLandscape = isLandscape,
                        showMuteButton = showMuteButton,
                        isMuted = isMuted,
                        onToggleMute = onToggleMute,
                        assetType = nextAsset.type,
                        assetDate = nextAsset.effectiveDate,
                        showButtonLabels = showButtonLabels,
                        onShowInfo = { infoAsset = nextAsset },
                        canUndo = canUndo,
                        isFullSize = isFullSize,
                        onToggleFullSize = onToggleFullSize,
                        isFullSizeLocked = isFullSizeLocked,
                        onToggleFullSizeLock = onToggleFullSizeLock,
                        supportsFullResolution = nextAsset.supportsFullResolution
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(isZoomedIn) {
                        if (isZoomedIn) return@pointerInput
                        val velocityTracker = VelocityTracker()
                        var isIgnored = false
                        detectDragGestures(
                            onDragStart = onDragStart@{ offset ->
                                isIgnored = isFlying
                                if (isIgnored) return@onDragStart
                                velocityTracker.resetTracking()
                                if (swipeX.value == 0f) tilt = tiltFactor(offset.y, size.height.toFloat())
                            },
                            onDragEnd = onDragEnd@{
                                if (isIgnored) return@onDragEnd
                                val velocity = velocityTracker.calculateVelocity()
                                scope.launch {
                                    if (currentIsHolding) {
                                        launch { swipeY.animateTo(0f) }
                                        launch { swipeX.animateTo(0f, motionScheme.fastSpatialSpec()) }
                                        wasHoldDetected = false
                                        pausedByHoldState = false
                                        return@launch
                                    }
                                    val currentX = swipeX.value
                                    val currentY = swipeY.value

                                    if (currentY > 120 && abs(currentX) < 100) {
                                        if (currentSwipeDownUsesAction) performSwipeDown(velocity.y) else close()
                                    } else if (currentY < -120 && abs(currentX) < 100) {
                                        close()
                                    } else if (currentX > 150) {
                                        performSwipe(true, velocity.x)
                                    } else if (currentX < -150) {
                                        performSwipe(false, velocity.x)
                                    } else {
                                        launch { swipeY.animateTo(0f) }
                                        launch { swipeX.animateTo(0f, motionScheme.fastSpatialSpec()) }
                                    }
                                }
                            },
                            onDragCancel = onDragCancel@{
                                if (isIgnored) return@onDragCancel
                                scope.launch {
                                    launch { swipeY.animateTo(0f) }
                                    launch { swipeX.animateTo(0f, motionScheme.fastSpatialSpec()) }
                                    wasHoldDetected = false
                                    pausedByHoldState = false
                                }
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                if (isIgnored || currentIsHolding) {
                                    return@detectDragGestures
                                }
                                velocityTracker.addPosition(change.uptimeMillis, change.position)
                                scope.launch {
                                    // With nothing to undo, a downward pull that would undo resists instead of following the finger.
                                    val resists = currentSwipeDownUsesAction && currentSwipeDown == SwipeAction.UNDO && !currentCanUndo
                                    val pullY = if (resists && swipeY.value >= 0f && dragAmount.y > 0f) dragAmount.y * 0.2f else dragAmount.y
                                    swipeY.snapTo(swipeY.value + pullY)
                                    swipeX.snapTo(swipeX.value + dragAmount.x)
                                }
                            }
                        )
                    }
                    .onGloballyPositioned { mediaOrigin = it.positionOnScreen() }
                    // The container transform: the card's rect grows to the screen while the fitted media inside it moves
                    // from its place in the card to its place here.
                    .graphicsLayer {
                        val origin = mediaOrigin
                        if (origin == null) {
                            alpha = 0f
                            return@graphicsLayer
                        }
                        val p = presence.value
                        val aspectRatio = asset.exifInfo?.displayAspectRatio
                            ?.let { if (rotation % 180 != 0) 1f / it else it }
                            ?.takeIf { it.isFinite() }
                        val full = Rect(Offset.Zero, size)
                        val fit = fitRect(size, aspectRatio)
                        // Read live, so a closing photo follows the card as the returning status bar pushes it down.
                        val card = cardBounds()?.translate(-origin.x, -origin.y)
                        val container = if (card != null) lerp(card, full, p) else full
                        val start = card?.let { fitRect(it.size, aspectRatio).translate(it.topLeft) }
                            ?: rectAround(fit.center, fit.width * 0.8f, fit.height * 0.8f)
                        val media = lerp(start, fit, p)
                        val scale = max(media.width / fit.width, media.height / fit.height)
                        transformOrigin = TransformOrigin(fit.center.x / size.width, fit.center.y / size.height)
                        scaleX = scale
                        scaleY = scale
                        translationX = media.center.x - fit.center.x
                        translationY = media.center.y - fit.center.y
                        // The container in the layer's own coordinates, with the card's corners at every scale.
                        shape = RoundRectClip(
                            Rect(
                                fit.center + (container.topLeft - media.center) / scale,
                                fit.center + (container.bottomRight - media.center) / scale
                            ),
                            cardCorner.toPx() / scale
                        )
                        clip = p != 1f
                        // Crossfades with the card: quickly on the way out of it. On the way back it fades over the second half
                        // and is gone before the spring's slow last stretch, so the media dissolves into the card as it lands.
                        alpha = when {
                            card == null -> p.coerceIn(0f, 1f)
                            isClosing -> ((p - 0.1f) / 0.4f).coerceIn(0f, 1f)
                            else -> (p / 0.15f).coerceIn(0f, 1f)
                        }
                    }
                    .offset { IntOffset(swipeX.value.roundToInt(), swipeY.value.roundToInt()) }
                    .graphicsLayer {
                        rotationZ = swipeX.value / 60f * tilt
                        shape = RoundedCornerShape(cardCorner)
                        clip = true
                    }
                    .drawBehind {
                        val darkness = presence.value.coerceIn(0f, 1f)
                        drawRect(lerp(cardColor, Color.Black, darkness), alpha = fadeAlpha)
                    },
                contentAlignment = Alignment.Center
            ) {
            val finalControlsVisible = controlsVisible && !isHoldingByPress && !wasHoldDetected

            Box(modifier = Modifier.fillMaxSize().layerBackdrop(mediaBackdrop), contentAlignment = Alignment.Center) {
            if (asset.type == "VIDEO" && exoPlayer != null) {
                SharedVideoPlayer(
                    player = exoPlayer,
                    isFullscreen = true,
                    assetId = asset.id,
                    baseUrl = baseUrlClean,
                    isMuted = isMuted,
                    isPaused = pausedByHoldState,
                    isVideoReady = isVideoReady,
                    showControls = finalControlsVisible && !isClosing,
                    fileSize = asset.exifInfo?.fileSizeInBytes,
                    showSize = showSizeIndicator,
                    onControllerVisibilityChanged = { /* Now handled externally via controlsVisible */ },
                    controlsOffset = controlsOffset,
                    videoSurfaceWrapper = { surface ->
                        Box(modifier = Modifier.fillMaxSize()) {
                            ZoomableBox(
                                modifier = Modifier.fillMaxSize(),
                                resetOnRelease = false,
                                onIsZoomedChanged = { isZoomedIn = it },
                                onTap = onMediaTap,
                                onPress = onMediaPress,
                                aspectRatio = zoomAspectRatio
                            ) {
                                val animatedRotation by animateFloatAsState(
                                    targetValue = rotation.toFloat(),
                                    animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(), label = "FullscreenVideoRotation"
                                )

                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer { rotationZ = animatedRotation }
                                        .rotateLayout(rotation)
                                ) {
                                    surface()
                                }
                            }

                            ViewerScrim(visible = finalControlsVisible && !isClosing)

                            if (showLoadingIndicator) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    WavyLoadingIndicator(size = 40.dp, delayed = true)
                                }
                            }
                        }
                    }
                )
            } else {
                ZoomableBox(
                    modifier = Modifier.fillMaxSize(),
                    resetOnRelease = false,
                    onIsZoomedChanged = { isZoomedIn = it },
                    onTap = onMediaTap,
                    onPress = onMediaPress,
                    aspectRatio = zoomAspectRatio
                ) {
                    val animatedRotation by animateFloatAsState(
                        targetValue = rotation.toFloat(),
                        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(), label = "FullscreenRotation"
                    )

                    val photoRequest = remember(asset.id, baseUrlClean, asset.isGif, isFullSize, asset.exifInfo?.orientation) {
                        if (isFullSize) {
                            fullResolutionRequest(context, baseUrlClean, asset)
                        } else {
                            ImageRequest.Builder(context)
                                .data(
                                    if (asset.isGif) "$baseUrlClean/api/assets/${asset.id}/original?edited=true"
                                    else "$baseUrlClean/api/assets/${asset.id}/thumbnail?format=WEBP&size=preview&edited=true"
                                )
                                .memoryCacheKey("${asset.id}-preview")
                                .placeholderMemoryCacheKey("${asset.id}-preview")
                                .crossfade(false)
                                .precision(Precision.INEXACT)
                                .build()
                        }
                    }

                    // A fresh painter per asset, so a previous asset's error state never draws over the next one.
                    key(asset.id) {
                    SubcomposeAsyncImage(
                        model = photoRequest,
                        contentDescription = null,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { rotationZ = animatedRotation }
                            .rotateLayout(rotation),
                        contentScale = ContentScale.Fit,
                        onSuccess = { isFullSizeLoaded = true },
                        error = {
                            AssetErrorView()
                        }
                    )
                    }

                    if (asset.isLivePhoto) {
                        AnimatedVisibility(
                            visible = isLivePhotoPlaying,
                            enter = EnterTransition.None,
                            exit = fadeOut(MaterialTheme.motionScheme.defaultEffectsSpec())
                        ) {
                            LivePhotoSurface(
                                videoId = asset.livePhotoVideoId.orEmpty(),
                                baseUrl = baseUrlClean,
                                isMuted = isMuted,
                                onFinished = { isLivePhotoPlaying = false },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { rotationZ = animatedRotation }
                                    .rotateLayout(rotation)
                            )
                        }
                    }
                }

                ViewerScrim(visible = finalControlsVisible && !isClosing)
            }
            }

            if (isFullSize && !isFullSizeLoaded && asset.type != "VIDEO") {
                // The preview stays visible underneath, so a thin ring rather than a filled loader.
                WavyLoadingIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    size = 40.dp,
                    delayed = true
                )
            }

            if (ownerName != null) {
                AnimatedVisibility(
                    visible = controlsVisible && !isHoldingByPress && !wasHoldDetected,
                    enter = fadeIn(MaterialTheme.motionScheme.slowEffectsSpec()),
                    exit = fadeOut(MaterialTheme.motionScheme.slowEffectsSpec()),
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = FullscreenBadgeTopPadding)
                ) {
                    OwnerPill(ownerName, mediaBackdrop)
                }
            }

            if ((showSizeIndicator || asset.isLivePhoto) && asset.type != "VIDEO") {
                PhotoPills(
                    visible = controlsVisible && !isHoldingByPress && !wasHoldDetected,
                    sizeInBytes = if (showSizeIndicator) asset.exifInfo?.fileSizeInBytes ?: 0L else null,
                    onLiveClick = if (asset.isLivePhoto) ({ isLivePhotoPlaying = !isLivePhotoPlaying }) else null,
                    isLandscape = isLandscape,
                    backdrop = mediaBackdrop,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }

            val swipeDownAvailable = canUndo || swipeDownAction != SwipeAction.UNDO
            if (swipeDownUsesAction && swipeDownAvailable && swipeY.value > abs(swipeX.value)) IndicatorBadge(
                stringResource(swipeDownAction.indicatorLabelRes),
                swipeDownAction.indicatorColor(),
                Alignment.TopCenter,
                swipeDownAction.hapticType,
                topPadding = FullscreenBadgeTopPadding
            ) { (swipeY.value / 200f).coerceIn(0f, 1f) * 0.9f }
            else if (swipeX.value > 0f) IndicatorBadge(
                stringResource(swipeRightAction.indicatorLabelRes),
                swipeRightAction.indicatorColor(),
                Alignment.TopStart,
                swipeRightAction.hapticType,
                topPadding = FullscreenBadgeTopPadding
            ) { (swipeX.value / 200f).coerceIn(0f, 1f) * 0.9f }
            else if (swipeX.value < 0f) IndicatorBadge(
                stringResource(swipeLeftAction.indicatorLabelRes),
                swipeLeftAction.indicatorColor(),
                Alignment.TopEnd,
                swipeLeftAction.hapticType,
                topPadding = FullscreenBadgeTopPadding
            ) { (-swipeX.value / 200f).coerceIn(0f, 1f) * 0.9f }

                Box(modifier = Modifier.fillMaxSize().graphicsLayer { alpha = presence.value.coerceIn(0f, 1f) }) {
                PreviewControls(
                    backdrop = mediaBackdrop.takeIf { asset.type != "VIDEO" },
                    visible = controlsVisible && !isHoldingByPress && !wasHoldDetected,
                    isFavorite = isFavorite,
                    onToggleFavorite = onToggleFavorite,
                    onClose = { close() },
                    onUndo = onUndo,
                    isLandscape = isLandscape,
                    showMuteButton = showMuteButton,
                    isMuted = isMuted,
                    onToggleMute = onToggleMute,
                    assetType = asset.type,
                    assetDate = asset.effectiveDate,
                    showButtonLabels = showButtonLabels,
                    onShowInfo = { infoAsset = asset },
                    canUndo = canUndo,
                    isFullSize = isFullSize,
                    onToggleFullSize = onToggleFullSize,
                    isFullSizeLocked = isFullSizeLocked,
                    onToggleFullSizeLock = onToggleFullSizeLock,
                    supportsFullResolution = asset.supportsFullResolution
                )
                }

        }
    }

        infoAsset?.let {
            AssetInfoDialog(
                asset = it,
                baseUrl = baseUrlClean,
                loadAlbumNames = loadAlbumNames,
                onDismiss = { infoAsset = null }
            )
        }
}
}
