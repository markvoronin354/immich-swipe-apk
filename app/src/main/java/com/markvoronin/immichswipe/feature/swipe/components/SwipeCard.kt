package com.markvoronin.immichswipe.feature.swipe.components


import androidx.activity.compose.BackHandler
import android.graphics.Bitmap
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.gestures.GestureCancellationException
import androidx.compose.foundation.gestures.PressGestureScope
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.outlined.VideocamOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import coil3.BitmapImage
import coil3.compose.SubcomposeAsyncImage
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.size.Precision
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.markvoronin.immichswipe.R
import com.markvoronin.immichswipe.core.AppLogger
import com.markvoronin.immichswipe.core.IconPosition
import com.markvoronin.immichswipe.core.PlaybackBehavior
import com.markvoronin.immichswipe.core.SwipeAction
import com.markvoronin.immichswipe.core.cache.VideoCache
import com.markvoronin.immichswipe.core.player.PlayerLoadControlFactory
import com.markvoronin.immichswipe.domain.model.Asset
import com.markvoronin.immichswipe.feature.common.WavyLoadingIndicator
import com.markvoronin.immichswipe.feature.swipe.models.SwipeCardActions
import com.markvoronin.immichswipe.feature.swipe.models.SwipeCardConfig
import com.markvoronin.immichswipe.feature.swipe.utils.formatSize
import com.markvoronin.immichswipe.feature.swipe.utils.fullResolutionRequest
import com.markvoronin.immichswipe.feature.swipe.utils.hapticType
import com.markvoronin.immichswipe.feature.swipe.utils.indicatorColor
import com.markvoronin.immichswipe.feature.swipe.utils.indicatorLabelRes
import com.markvoronin.immichswipe.feature.swipe.utils.rememberContinuousRotation
import com.markvoronin.immichswipe.feature.swipe.utils.rotateLayout
import com.markvoronin.immichswipe.feature.swipe.utils.tiltFactor
import com.markvoronin.immichswipe.ui.theme.FloatingSurfaces
import com.markvoronin.immichswipe.ui.theme.FrostEffect
import com.markvoronin.immichswipe.ui.theme.LocalFloatingSurfaces
import com.markvoronin.immichswipe.ui.theme.hasOwnSurfaces
import com.markvoronin.immichswipe.ui.theme.isGlass
import com.markvoronin.immichswipe.ui.theme.isNeumorphic
import com.markvoronin.immichswipe.ui.theme.photoCardColor
import com.markvoronin.immichswipe.ui.theme.photoPane
import com.markvoronin.immichswipe.ui.theme.photoPaneRim
import com.markvoronin.immichswipe.ui.theme.pressed
import com.markvoronin.immichswipe.ui.theme.raised
import com.markvoronin.immichswipe.ui.theme.reliefContainerColor
import com.markvoronin.immichswipe.ui.theme.reliefOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.time.Duration.Companion.milliseconds

// How small a card shrinks to while it is dropped on the album or rating strip.
private const val DropScale = 0.4f

private val CardCorner = 28.dp

/** The rim between a card's edge and its photo. Only neumorphic cards have one; the photo covers a glass card's. */
@Composable
@ReadOnlyComposable
internal fun cardFrameWidth(): Dp = if (isNeumorphic()) 4.dp else 0.dp

@Composable
@ReadOnlyComposable
internal fun cardPhotoCorner(): Dp = CardCorner - cardFrameWidth()

/**
 * The inside of the card's rim, which the photo covers as far as it reaches. The controls' relief is painted on it, and
 * fades out short of the rim, which leaves the card's own edge unbroken.
 */
@Composable
private fun PhotoWindow(controlsHidden: Boolean, cardAlpha: () -> Float, content: @Composable BoxScope.(FloatingSurfaces) -> Unit) {
    val reliefAlpha = animateFloatAsState(
        targetValue = if (controlsHidden) 0f else 1f,
        animationSpec = MaterialTheme.motionScheme.slowEffectsSpec(), // As the controls themselves.
        label = "controlsRelief"
    )
    val rim = cardFrameWidth()
    val surfaces = remember(reliefAlpha, rim) { FloatingSurfaces(reliefAlpha, rim) }
    val shape = RoundedCornerShape(cardPhotoCorner())
    CompositionLocalProvider(LocalFloatingSurfaces provides surfaces) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(rim)
                .then(surfaces.pageModifier)
                // The inner shadow is temporarily disabled; uncomment to restore it.
                // .pressed(shape)
                .photoPaneRim(shape, cardAlpha)
                .clip(shape)
                .reliefOf(surfaces)
        ) {
            content(surfaces)
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun SwipeCard(
    asset: Asset,
    isNext: Boolean,
    isFullscreenOpen: Boolean,
    enterFromBelow: Boolean = false,
    onEnterFinished: () -> Unit = {},
    onPhotoShown: () -> Unit = {},
    providedPlayer: ExoPlayer? = null,
    isMuted: Boolean = false,
    topCardSwipeOffset: Float = 0f,
    controls: CardControlsState = remember { CardControlsState() },
    // Whether the corner buttons only come up for a few seconds after a tap.
    autoHideButtons: Boolean = false,
    config: SwipeCardConfig,
    actions: SwipeCardActions
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val baseUrl = config.baseUrl.removeSuffix("/")
    val lifecycleOwner = LocalLifecycleOwner.current

    val scope = rememberCoroutineScope()
    val motionScheme = MaterialTheme.motionScheme
    val offsetX = remember(asset.id) { Animatable(0f) }
    // Where the card was let go of to fly off sideways, or null while it isn't.
    var flungFrom by remember(asset.id) { mutableStateOf<Float?>(null) }
    // A card restored by undo starts below the screen and glides up into the stack.
    val offsetY = remember(asset.id) { Animatable(if (enterFromBelow && !isNext) 1500f else 0f) }
    // Bounded so the bouncy springs can't carry the metadata panel past fully open or fully closed.
    val panelProgress = remember(asset.id) { Animatable(0f).apply { updateBounds(0f, 1f) } }
    // How far (px) the open metadata panel is being pulled past fully open; it stretches taller and squashes narrower.
    val panelStretch = remember(asset.id) { Animatable(0f) }
    // The card's own colour is drawn first so transparent letterbox pixels don't smear into the glass.
    val cardColor = photoCardColor()
    // Only set in the glass style, whose buttons show a blurred copy of it.
    var photo by remember(asset.id) { mutableStateOf<Bitmap?>(null) }
    val glassBackdrop = rememberLayerBackdrop {
        drawRect(cardColor)
        drawContent()
    }
    val isGlass = isGlass()
    val onPhotoLoaded: (SuccessResult) -> Unit = { if (isGlass) photo = (it.image as? BitmapImage)?.bitmap }
    var isEnteringFromBelow by remember(asset.id) { mutableStateOf(offsetY.value != 0f) }

    // Albums containing this asset, fetched the first time its metadata panel is opened.
    var albumNames by remember(asset.id) { mutableStateOf<List<String>?>(null) }
    val isMetadataOpen by remember { derivedStateOf { panelProgress.value > 0f } }
    BackHandler(enabled = isMetadataOpen && !isNext && !isFullscreenOpen) {
        scope.launch { panelProgress.animateTo(0f, motionScheme.fastSpatialSpec()) }
    }
    DisposableEffect(controls, isMetadataOpen, isNext) {
        val isOpenOnTop = isMetadataOpen && !isNext
        if (isOpenOnTop) controls.isPanelOpen = true
        onDispose { if (isOpenOnTop) controls.isPanelOpen = false }
    }
    LaunchedEffect(asset.id, isMetadataOpen) {
        val wantsAlbumNames = config.showAlbums && !isNext && albumNames == null
        if (isMetadataOpen && wantsAlbumNames) {
            albumNames = actions.loadAlbumNames(asset.id)
        }
    }

    // An undo or a jump can put this card back behind another one while it flies off. Moving it back also ends the flight,
    // and with it the swipe.
    LaunchedEffect(isNext) {
        if (isNext) {
            flungFrom = null
            offsetX.snapTo(0f)
            offsetY.snapTo(0f)
        }
    }

    LaunchedEffect(offsetY) {
        if (isEnteringFromBelow) {
            try {
                // The long way up would turn the expressive bounce into a big overshoot.
                offsetY.animateTo(0f, MotionScheme.standard().defaultSpatialSpec())
            } finally {
                isEnteringFromBelow = false
            }
        }
    }

    // Directional lock for gestures
    var dragDirection by remember { mutableIntStateOf(0) } // 0: undecided, 1: free drag (keep/delete/undo), 2: vertical (up/metadata)

    // Reported once the restored card is at rest and untouched. A grab for another undo removes this card first, so the hold carries over.
    LaunchedEffect(offsetY) {
        if (isEnteringFromBelow) {
            snapshotFlow {
                dragDirection == 0 && !offsetY.isRunning && offsetY.value == 0f && offsetX.value == 0f
            }.first { it }
            onEnterFinished()
        }
    }

    var isHoldingByPress by remember(asset.id) { mutableStateOf(value = false) }
    var wasHoldDetected by remember(asset.id) { mutableStateOf(value = false) }
    val currentIsHolding by rememberUpdatedState(isHoldingByPress || wasHoldDetected)
    val currentCanUndo by rememberUpdatedState(config.canUndo)
    val currentSwipeLeft by rememberUpdatedState(config.swipeLeftAction)
    val currentSwipeRight by rememberUpdatedState(config.swipeRightAction)
    val currentSwipeUp by rememberUpdatedState(config.swipeUpAction)
    val currentSwipeDown by rememberUpdatedState(config.swipeDownAction)
    // Pulled far enough down with Album or Rating on swipe down, the card shrinks to a thumbnail to drop on an album or a star.
    var isDropMode by remember(asset.id) { mutableStateOf(false) }
    // Where on the card the finger took hold of it, which the thumbnail keeps under the finger.
    var dropAnchor by remember(asset.id) { mutableStateOf(Offset.Zero) }
    // From where the finger took hold of the card, kept until the next drag so it also settles and flies off that way.
    var tilt by remember(asset.id) { mutableFloatStateOf(1f) }
    val dropScale by animateFloatAsState(
        targetValue = if (isDropMode) DropScale else 1f,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "DropScale"
    )
    DisposableEffect(asset.id) {
        onDispose { if (isDropMode) actions.onAlbumDrag(null) }
    }
    // Far enough that a card pulled down or up leaves the window, wherever the card sits in it.
    val currentWindowHeight by rememberUpdatedState(LocalWindowInfo.current.containerSize.height.toFloat())
    var ignoreNextTap by remember(asset.id) { mutableStateOf(value = false) }
    val controlsHidden = controls.allHidden
    val buttonsHidden = controls.buttonsHidden(autoHideButtons)
    // Buttons that hide by themselves leave their room to the pills, which move back out of the way when they come up.
    val buttonPresence = animateFloatAsState(
        targetValue = if (autoHideButtons && buttonsHidden) 0f else 1f,
        animationSpec = motionScheme.slowSpatialSpec(), // As the buttons themselves.
        label = "ButtonPresence"
    )
    var topStartButtons by remember { mutableStateOf(IntSize.Zero) }
    var topEndButtons by remember { mutableStateOf(IntSize.Zero) }
    var bottomStartButtons by remember { mutableStateOf(IntSize.Zero) }
    var bottomEndButtons by remember { mutableStateOf(IntSize.Zero) }
    // How far the size pill reaches down from the card's top edge, and the time pill up from its bottom edge, so the badges stay clear of them.
    var sizePillHeight by remember { mutableIntStateOf(0) }
    var timePillHeight by remember { mutableIntStateOf(0) }

    var isVideoReady by remember(asset.id) { mutableStateOf(value = false) }
    var showLoadingIndicator by remember(asset.id, providedPlayer) {
        val isSameAsset = providedPlayer?.currentMediaItem?.mediaId == asset.id
        mutableStateOf(asset.type == "VIDEO" && !(isSameAsset && providedPlayer.playbackState == Player.STATE_READY))
    }
    var showMuteIndicator by remember { mutableStateOf(value = false) }
    var isFullSizeLoaded by remember(asset.id, config.isFullSize) { mutableStateOf(value = false) }
    var isLivePhotoPlaying by remember(asset.id) { mutableStateOf(value = false) }

    LaunchedEffect(showMuteIndicator) {
        if (showMuteIndicator) {
            delay(1000.milliseconds)
            showMuteIndicator = false
        }
    }

    var metadataHeightPx by remember(asset.id) { mutableFloatStateOf(0f) }
    val maxHeightPx = with(density) { 300.dp.toPx() }

    val internalExoPlayer = remember(asset.id, isNext, isFullscreenOpen) {
        if (asset.type == "VIDEO" && !isNext && providedPlayer == null && !isFullscreenOpen) {
            val loadControl = PlayerLoadControlFactory.createSwipeLoadControl(context)
            
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build()
            val handleAudioFocus = (config.playbackBehavior != PlaybackBehavior.IGNORE)

            ExoPlayer.Builder(context)
                .setLoadControl(loadControl)
                .setAudioAttributes(audioAttributes, handleAudioFocus)
                .build().apply {

                repeatMode = Player.REPEAT_MODE_ONE
                val videoUrl = "$baseUrl/api/assets/${asset.id}/video/playback"
                val dataSourceFactory = VideoCache.getCacheDataSourceFactory(context)
                val mediaSource = ProgressiveMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(MediaItem.Builder()
                        .setUri(videoUrl)
                        .setMediaId(asset.id)
                        .setCustomCacheKey(asset.id)
                        .build())
                setMediaSource(mediaSource)
                prepare()
                playWhenReady = true
            }
        } else null
    }

    val exoPlayer = providedPlayer ?: internalExoPlayer

    LaunchedEffect(exoPlayer) {
        if (exoPlayer == null) {
            isVideoReady = false
        }
    }

    LaunchedEffect(asset.id, isVideoReady) {
        AppLogger.d("SwipeCard", "Video readiness: ready=$isVideoReady, indicator=$showLoadingIndicator, asset=${asset.id}")
        if (isVideoReady) {
            showLoadingIndicator = false
        } else if (asset.type == "VIDEO" && !isNext) {
            delay(500.milliseconds)
            if (!isVideoReady) {
                showLoadingIndicator = true
            }
        }
    }

     LaunchedEffect(internalExoPlayer, isMuted) {
        internalExoPlayer?.volume = if (isMuted) 0f else 1f
    }

    ExoPlayerLifecycleEffect(
        exoPlayer = exoPlayer,
        assetId = asset.id,
        lifecycleOwner = lifecycleOwner,
        isFullscreenOpen = isFullscreenOpen,
        isNext = isNext,
        isMuted = isMuted,
        internalExoPlayer = internalExoPlayer,
        onVideoReadyChange = { isVideoReady = it },
        onShowLoadingIndicatorChange = { showLoadingIndicator = it }
    )

    LaunchedEffect(isNext) {
        if (!isNext) {
            snapshotFlow {
                // A card pulled down to swipe, not to undo, or up to swipe, not to show details, moves the cards around
                // it like a sideways swipe does.
                val pulledDown = currentSwipeDown != SwipeAction.UNDO && !currentSwipeDown.isDropTarget && !isEnteringFromBelow && offsetY.value > abs(offsetX.value)
                val pulledUp = currentSwipeUp != SwipeAction.DETAILS && -offsetY.value > abs(offsetX.value)
                if (pulledDown || pulledUp) offsetY.value else offsetX.value
            }.collect { offset ->
                actions.onSwipeOffsetChanged(offset)
            }
        }
    }

    val swipeProgress = (abs(topCardSwipeOffset) / 800f).coerceIn(0f, 1f)
    val targetScale = if (isNext) 0.85f + (0.15f * swipeProgress) else 1f
    val targetAlpha = if (isNext) 0.6f + (0.4f * swipeProgress) else 1f

    val isTracking = topCardSwipeOffset != 0f

    // The standard scheme doesn't overshoot, so a card promoted by a tap settles without the expressive bounce.
    val animatedScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = if (isTracking) tween(0) else MotionScheme.standard().fastSpatialSpec(),
        label = "ScaleAnimation"
    )

    val animatedAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = if (isTracking) tween(0) else motionScheme.defaultEffectsSpec(),
        label = "AlphaAnimation"
    )

    // Shared by the photo and the video. A tap closes an open metadata panel; otherwise, with tap-to-swipe on, a tap near
    // either edge swipes. A long press hides the controls until the next tap. Buttons that hide by themselves come up with a
    // tap that does nothing else, once it can't become a double tap. Videos only pause from their time pill.
    val haptic = LocalHapticFeedback.current
    val onMediaTap: (Offset, IntSize) -> Unit = { offset, size ->
        if (panelProgress.value > 0.1f) {
            scope.launch { panelProgress.animateTo(0f, motionScheme.fastSpatialSpec()) }
        } else if (!ignoreNextTap) {
            val width = size.width.toFloat()
            when {
                config.tapToSwipeEnabled && offset.x < width * 0.3f -> actions.onSwipe(config.swipeLeftAction)
                config.tapToSwipeEnabled && offset.x > width * 0.7f -> actions.onSwipe(config.swipeRightAction)
                autoHideButtons -> {
                    controls.togglePeek()
                    haptic.performHapticFeedback(if (controls.isPeeking) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
                }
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
            when {
                controls.allHidden -> {
                    controls.showAll()
                    haptic.performHapticFeedback(HapticFeedbackType.ToggleOn)
                    ignoreNextTap = true
                }

                panelProgress.value > 0.1f -> {
                    scope.launch { panelProgress.animateTo(0f, motionScheme.fastSpatialSpec()) }
                    ignoreNextTap = true
                }

                config.tapToSwipeEnabled && offset.x < width * 0.3f -> {
                    actions.onSwipe(config.swipeLeftAction)
                    ignoreNextTap = true
                }

                config.tapToSwipeEnabled && offset.x > width * 0.7f -> {
                    actions.onSwipe(config.swipeRightAction)
                    ignoreNextTap = true
                }
            }
        } else {
            ignoreNextTap = true
            isHoldingByPress = true
            wasHoldDetected = true
            if (!controls.allHidden) {
                controls.hideAll()
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }
            try {
                awaitRelease()
                isHoldingByPress = false
                wasHoldDetected = false
            } catch (_: GestureCancellationException) {
                isHoldingByPress = false
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .deleteLight(
                offset = { if (isNext) Offset.Zero else Offset(offsetX.value, offsetY.value) },
                flungFrom = { flungFrom },
                isDelete = { offset -> (if (offset < 0f) currentSwipeLeft else currentSwipeRight) == SwipeAction.DELETE }
            )
    ) {
        Card(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(isNext, asset.id) {
                    if (isNext) return@pointerInput
                    var startProgress = 0f
                    var startTouchPos = Offset.Zero
                    val velocityTracker = VelocityTracker()
                    // Of the card rather than the finger, which it doesn't follow everywhere.
                    val cardVelocityTracker = VelocityTracker()
                    // A drag that starts while the card flies off is ignored: it would catch the card and lose its swipe.
                    var isFlying = false
                    var isIgnored = false
                    suspend fun fly(
                        along: Animatable<Float, AnimationVector1D>,
                        target: Float,
                        velocity: Float,
                        across: Animatable<Float, AnimationVector1D>? = null,
                        acrossVelocity: Float = 0f
                    ) {
                        isFlying = true
                        try {
                            flyOff(along, target, velocity, across, acrossVelocity)
                        } finally {
                            isFlying = false
                        }
                    }

                    // The deck drops a swiped card, which cancels this. A card that is still here has to come back into view.
                    suspend fun returnIfKept() {
                        delay(500.milliseconds)
                        flungFrom = null
                        offsetX.snapTo(0f)
                        offsetY.snapTo(0f)
                    }

                    detectDragGestures(
                        onDragStart = onDragStart@{ offset ->
                            isIgnored = isFlying
                            if (isIgnored) return@onDragStart
                            dragDirection = 0
                            flungFrom = null
                            startProgress = panelProgress.value
                            startTouchPos = offset
                            velocityTracker.resetTracking()
                            cardVelocityTracker.resetTracking()
                        },
                        onDragEnd = onDragEnd@{
                            if (isIgnored) return@onDragEnd
                            scope.launch {
                                launch { panelStretch.animateTo(0f, motionScheme.fastSpatialSpec()) }
                                if (currentIsHolding) {
                                    offsetX.animateTo(0f, motionScheme.fastSpatialSpec())
                                    offsetY.animateTo(0f, motionScheme.fastSpatialSpec())
                                    panelProgress.animateTo(startProgress, motionScheme.fastSpatialSpec())
                                    dragDirection = 0
                                    wasHoldDetected = false
                                    return@launch
                                }
                                val currentX = offsetX.value
                                val currentY = offsetY.value
                                val currentProgress = panelProgress.value
                                val velocity = velocityTracker.calculateVelocity()
                                val velocityY = velocity.y
                                val velocityX = velocity.x

                                val (cardVelocityX, cardVelocityY) = cardVelocityTracker.calculateVelocity()

                                if (dragDirection == 1) { // Free drag: the card follows the finger on both axes
                                    val isFlickRight = velocityX > 1000f && currentX >= -50f
                                    val isFlickLeft = velocityX < -1000f && currentX <= 50f
                                    val isFlickDown = velocityY > 1000f
                                    val isPullDown = currentY > abs(currentX) && (currentY > 250 || isFlickDown)
                                    val isFlickUp = velocityY < -1000f
                                    val isPullUp = currentSwipeUp != SwipeAction.DETAILS && -currentY > abs(currentX) && (currentY < -250 || isFlickUp)
                                    if (isDropMode || (isPullDown && currentSwipeDown.isDropTarget)) {
                                        val dropped = isDropMode && actions.onAlbumDrop()
                                        isDropMode = false
                                        if (dropped) {
                                            offsetY.animateTo(currentWindowHeight, tween(150))
                                        } else {
                                            launch { offsetY.animateTo(0f, motionScheme.fastSpatialSpec()) }
                                            offsetX.animateTo(0f, motionScheme.fastSpatialSpec())
                                        }
                                    } else if (isPullDown && currentSwipeDown != SwipeAction.UNDO) {
                                        fly(offsetY, currentWindowHeight, cardVelocityY, offsetX, cardVelocityX)
                                        actions.onSwipe(currentSwipeDown)
                                        returnIfKept()
                                    } else if (currentCanUndo && isPullDown) {
                                        fly(offsetY, maxOf(1500f, currentY), cardVelocityY)
                                        actions.onUndo()
                                        returnIfKept()
                                    } else if (isPullUp) {
                                        fly(offsetY, -currentWindowHeight, cardVelocityY, offsetX, cardVelocityX)
                                        actions.onSwipe(currentSwipeUp)
                                        returnIfKept()
                                    } else if (currentX > 250 || isFlickRight) {
                                        flungFrom = currentX
                                        fly(offsetX, maxOf(FlingDistance, currentX), cardVelocityX, offsetY, cardVelocityY)
                                        actions.onSwipe(currentSwipeRight)
                                        returnIfKept()
                                    } else if (currentX < -250 || isFlickLeft) {
                                        flungFrom = currentX
                                        fly(offsetX, minOf(-FlingDistance, currentX), cardVelocityX, offsetY, cardVelocityY)
                                        actions.onSwipe(currentSwipeLeft)
                                        returnIfKept()
                                    } else {
                                        launch { offsetY.animateTo(0f, motionScheme.fastSpatialSpec()) }
                                        offsetX.animateTo(0f, motionScheme.fastSpatialSpec())
                                    }
                                } else if (dragDirection == 2) { // Vertical metadata
                                    if (offsetX.value != 0f) {
                                        offsetX.snapTo(0f)
                                    }
                                    val heightPx = if (metadataHeightPx > 0f) metadataHeightPx else maxHeightPx
                                    val progressVelocity = if (heightPx > 0f) -velocityY / heightPx else 0f

                                    val targetProgress = if (velocityY < -500f) {
                                        1f
                                    } else if (velocityY > 500f) {
                                        0f
                                    } else if (currentProgress >= 0.4f) {
                                        1f
                                    } else {
                                        0f
                                    }

                                    if (targetProgress == 1f && velocityY < -500f) {
                                        // A fast flick kicks the panel into a stretch that bounces back; the faster, the bigger.
                                        launch {
                                            panelStretch.animateTo(
                                                0f,
                                                spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
                                                initialVelocity = (-velocityY * 0.6f).coerceAtMost(3000f)
                                            )
                                        }
                                    }
                                    panelProgress.animateTo(
                                        targetValue = targetProgress,
                                        initialVelocity = progressVelocity,
                                        animationSpec = motionScheme.fastSpatialSpec()
                                    )
                                } else {
                                    // Small movement, reset both
                                    offsetX.animateTo(0f, motionScheme.fastSpatialSpec())
                                    offsetY.animateTo(0f, motionScheme.fastSpatialSpec())
                                    panelProgress.animateTo(startProgress, motionScheme.fastSpatialSpec())
                                }
                                dragDirection = 0
                            }
                        },
                        onDragCancel = onDragCancel@{
                            if (isIgnored) return@onDragCancel
                            if (isDropMode) {
                                isDropMode = false
                                actions.onAlbumDrag(null)
                            }
                            scope.launch {
                                launch { panelStretch.animateTo(0f, motionScheme.fastSpatialSpec()) }
                                if (currentIsHolding) {
                                    offsetX.animateTo(0f, motionScheme.fastSpatialSpec())
                                    offsetY.animateTo(0f, motionScheme.fastSpatialSpec())
                                    panelProgress.animateTo(startProgress, motionScheme.fastSpatialSpec())
                                    dragDirection = 0
                                    wasHoldDetected = false
                                    return@launch
                                }
                                val currentProgress = panelProgress.value
                                val velocity = velocityTracker.calculateVelocity()
                                val velocityY = velocity.y

                                if (dragDirection == 1) {
                                    launch { offsetY.animateTo(0f, motionScheme.fastSpatialSpec()) }
                                    offsetX.animateTo(0f, motionScheme.fastSpatialSpec())
                                } else {
                                    if (offsetX.value != 0f) {
                                        offsetX.snapTo(0f)
                                    }
                                    if (offsetY.value != 0f) {
                                        offsetY.snapTo(0f)
                                    }
                                }
                                if (dragDirection == 2 || currentProgress > 0.1f) {
                                    val heightPx = if (metadataHeightPx > 0f) metadataHeightPx else maxHeightPx
                                    val progressVelocity = if (heightPx > 0f) -velocityY / heightPx else 0f
                                    val targetProgress = if (velocityY < -500f) 1f else if (velocityY > 500f) 0f else if (currentProgress >= 0.4f) 1f else 0f
                                    panelProgress.animateTo(
                                        targetValue = targetProgress,
                                        initialVelocity = progressVelocity,
                                        animationSpec = motionScheme.fastSpatialSpec()
                                    )
                                } else {
                                    panelProgress.animateTo(startProgress, motionScheme.fastSpatialSpec())
                                }
                                dragDirection = 0
                            }
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            if (isIgnored || currentIsHolding) {
                                return@detectDragGestures
                            }
                            velocityTracker.addPosition(change.uptimeMillis, change.position)

                            val totalDX = change.position.x - startTouchPos.x
                            val totalDY = change.position.y - startTouchPos.y
                            val accumulatedDX = abs(totalDX)
                            val accumulatedDY = abs(totalDY)

                            // Cards travel downwards, and upwards when swipe up is an action. With nothing to undo the card
                            // resists the pull instead of following the finger, unless pulling down is a swipe of its own.
                            val followsPull = currentCanUndo || currentSwipeDown != SwipeAction.UNDO
                            val dragY = if (currentSwipeUp != SwipeAction.DETAILS && totalDY < 0) totalDY
                            else (if (followsPull) totalDY else totalDY * 0.2f).coerceAtLeast(0f)
                            cardVelocityTracker.addPosition(change.uptimeMillis, Offset(totalDX, dragY))

                            if (dragDirection == 0) {
                                // Decision threshold: 12 pixels of movement
                                if (accumulatedDX > 12f || accumulatedDY > 12f) {
                                    dragDirection = if (startProgress > 0.1f && accumulatedDY > 5f) {
                                        2
                                    } else if (accumulatedDY > accumulatedDX && totalDY < 0 && currentSwipeUp == SwipeAction.DETAILS) {
                                        2 // up (metadata)
                                    } else {
                                        1
                                    }

                                    when (dragDirection) {
                                        1 -> {
                                            // Set here, as the offset jumps to the finger, so a card caught while settling doesn't flip first.
                                            tilt = tiltFactor(startTouchPos.y, size.height.toFloat())
                                            scope.launch {
                                                panelProgress.snapTo(startProgress)
                                                offsetX.snapTo(totalDX)
                                                offsetY.snapTo(dragY)
                                            }
                                        }
                                        else -> {
                                            scope.launch {
                                                if (offsetX.value != 0f) {
                                                    offsetX.snapTo(0f)
                                                }
                                                if (offsetY.value != 0f) {
                                                    offsetY.snapTo(0f)
                                                }
                                                val heightPx = if (metadataHeightPx > 0f) metadataHeightPx else maxHeightPx
                                                if (heightPx > 0f) {
                                                    val initialProgress = (startProgress - totalDY / heightPx).coerceIn(0f, 1f)
                                                    panelProgress.snapTo(initialProgress)
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                if (dragDirection == 1 && currentSwipeDown.isDropTarget) {
                                    // Down past the threshold the strip rises; back above the lower one it goes away again.
                                    if (!isDropMode && totalDY > 120f && totalDY > accumulatedDX) {
                                        isDropMode = true
                                        dropAnchor = startTouchPos
                                    } else if (isDropMode && totalDY < 60f) {
                                        isDropMode = false
                                        actions.onAlbumDrag(null)
                                    }
                                    if (isDropMode) actions.onAlbumDrag(change.position)
                                }
                                scope.launch {
                                    if (dragDirection == 1) {
                                        offsetX.snapTo(totalDX)
                                        offsetY.snapTo(dragY)
                                    } else if (dragDirection == 2) {
                                        val heightPx = if (metadataHeightPx > 0f) metadataHeightPx else maxHeightPx
                                        if (heightPx > 0f) {
                                            val pull = -dragAmount.y
                                            val maxStretch = heightPx * 0.15f
                                            if (panelProgress.value >= 1f && (pull > 0f || panelStretch.value > 0f)) {
                                                // Past fully open: the panel follows the finger with growing resistance.
                                                val resist = (1f - panelStretch.value / maxStretch).coerceAtLeast(0f)
                                                val delta = if (pull > 0f) pull * 0.5f * resist else pull
                                                panelStretch.snapTo((panelStretch.value + delta).coerceIn(0f, maxStretch))
                                            } else {
                                                panelProgress.snapTo((panelProgress.value + pull / heightPx).coerceIn(0f, 1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    )
                }
                .graphicsLayer {
                    val scale = animatedScale * dropScale
                    scaleX = scale
                    scaleY = scale
                    if (!isNext) {
                        val dx = offsetX.value
                        val dy = offsetY.value
                        val angle = dx / 40f * tilt
                        rotationZ = angle
                        translationX = dx
                        translationY = dy
                        // Shrinking about the center and tilting would carry the grabbed point away from the finger, which
                        // is at the anchor plus the drag. Moving the card by the gap, as it shrinks, keeps the thumbnail under it.
                        val shrunk = ((1f - dropScale) / (1f - DropScale)).coerceIn(0f, 1f)
                        if (shrunk > 0f) {
                            val radians = Math.toRadians(angle.toDouble())
                            val fromCenterX = dropAnchor.x - size.width / 2
                            val fromCenterY = dropAnchor.y - size.height / 2
                            val gapX = fromCenterX - scale * (fromCenterX * cos(radians) - fromCenterY * sin(radians)).toFloat()
                            val gapY = fromCenterY - scale * (fromCenterX * sin(radians) + fromCenterY * cos(radians)).toFloat()
                            translationX = dx + shrunk * gapX
                            translationY = dy + shrunk * gapY
                        }
                    }
                }
                .then(
                    if (isGlass) {
                        Modifier.photoPane(RoundedCornerShape(CardCorner), alpha = { animatedAlpha })
                    } else {
                        Modifier.raised(RoundedCornerShape(CardCorner), alpha = { animatedAlpha })
                    }
                ),
            elevation = CardDefaults.cardElevation(defaultElevation = if (hasOwnSurfaces()) 0.dp else 8.dp),
            colors = CardDefaults.cardColors(containerColor = reliefContainerColor(cardColor)),
            shape = RoundedCornerShape(CardCorner)
        ) {
            val animatedRotation by animateFloatAsState(targetValue = rememberContinuousRotation(config.rotationAngle), animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(), label = "rotationZ")
            val photoAspectRatio = asset.exifInfo?.displayAspectRatio?.let { if (config.rotationAngle % 180 != 0) 1f / it else it }
            // As loaded: the metadata can be missing, or from before an edit.
            var photoSize by remember(asset.id) { mutableStateOf(Size.Unspecified) }
            PhotoWindow(controlsHidden, cardAlpha = { animatedAlpha }) { surfaces ->
                if (isGlass) FrostEffect(surfaces, photo, cardColor, config.rotationAngle, corner = with(density) { photoCorner().toPx() })
                // Everything inside is recorded live so the metadata panel can refract it.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        // Videos record through SharedVideoPlayer instead, so their controls aren't captured.
                        .then(if (asset.type == "VIDEO") Modifier else Modifier.layerBackdrop(glassBackdrop))
                ) {
                if (asset.type == "VIDEO") {
                    val placeholderRequest = remember(asset.id, baseUrl) {
                        ImageRequest.Builder(context)
                            .data("$baseUrl/api/assets/${asset.id}/thumbnail?format=WEBP&size=preview&edited=true")
                            .memoryCacheKey("${asset.id}-preview")
                            .placeholderMemoryCacheKey("${asset.id}-preview")
                            .allowHardware(true)
                            .crossfade(false)
                            .precision(Precision.INEXACT)
                            .build()
                    }

                    // Render base thumbnail until video is ready to prevent flicker when transitioning cards or loading
                    if (!isVideoReady || exoPlayer == null) {
                        SubcomposeAsyncImage(
                            model = placeholderRequest,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { rotationZ = animatedRotation }
                                .rotateLayout(config.rotationAngle)
                                .photoCorners(photoSize),
                            onSuccess = {
                                photoSize = it.painter.intrinsicSize
                                onPhotoShown()
                            },
                            error = {
                                AssetErrorView(
                                    isOnCard = true,
                                    title = stringResource(R.string.swipe_video_error),
                                    icon = Icons.Outlined.VideocamOff
                                )
                            }
                        )
                    }

                    if (!isNext && exoPlayer != null && !isFullscreenOpen) {
                        SharedVideoPlayer(
                            player = exoPlayer,
                            isFullscreen = false,
                            assetId = asset.id,
                            baseUrl = baseUrl,
                            isMuted = isMuted,
                            isVideoReady = isVideoReady,
                            showControls = !controlsHidden,
                            // The player records its own video surface here, leaving its controls out of the panel's glass.
                            backdrop = glassBackdrop,
                            bottomStartObstacle = bottomStartButtons,
                            bottomEndObstacle = bottomEndButtons,
                            obstaclePresence = { buttonPresence.value },
                            onIndicatorsHeightChange = { timePillHeight = it },
                            videoSurfaceWrapper = { surface ->
                                ZoomableBox(
                                    modifier = Modifier.fillMaxSize(),
                                    resetOnRelease = true,
                                    aspectRatio = photoAspectRatio,
                                    onTap = onMediaTap,
                                    onDoubleTap = actions.onDoubleTap,
                                    onPress = onMediaPress
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer { rotationZ = animatedRotation }
                                            .rotateLayout(config.rotationAngle)
                                    ) {
                                        surface()
                                    }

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
                    }
                } else {
                    val photoRequest = remember(asset.id, baseUrl, asset.isGif, config.isFullSize, asset.exifInfo?.orientation) {
                        if (config.isFullSize) {
                            fullResolutionRequest(context, baseUrl, asset)
                        } else {
                            ImageRequest.Builder(context)
                                .data(
                                    if (asset.isGif) "$baseUrl/api/assets/${asset.id}/original?edited=true"
                                    else "$baseUrl/api/assets/${asset.id}/thumbnail?format=WEBP&size=preview&edited=true"
                                )
                                .memoryCacheKey("${asset.id}-preview")
                                .placeholderMemoryCacheKey("${asset.id}-preview")
                                .allowHardware(true)
                                .crossfade(false)
                                .precision(Precision.INEXACT)
                                .build()
                        }
                    }
                    ZoomableBox(
                        modifier = Modifier.fillMaxSize(),
                        resetOnRelease = true,
                        enabled = !isNext,
                        aspectRatio = photoAspectRatio,
                        onTap = onMediaTap,
                        onDoubleTap = actions.onDoubleTap,
                        onPress = onMediaPress
                    ) {
                        SubcomposeAsyncImage(
                            model = photoRequest,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { rotationZ = animatedRotation }
                                .rotateLayout(config.rotationAngle)
                                .photoCorners(photoSize),
                            onSuccess = {
                                isFullSizeLoaded = true
                                photoSize = it.painter.intrinsicSize
                                onPhotoLoaded(it.result)
                                onPhotoShown()
                            },
                            // Fall back to the preview rather than an error view when the original fails.
                            onError = { if (config.isFullSize) actions.onFullSizeFailed() },
                            error = {
                                AssetErrorView(isOnCard = true)
                            }
                        )

                        if (asset.isLivePhoto && !isNext) {
                            androidx.compose.animation.AnimatedVisibility(
                                visible = isLivePhotoPlaying && !isFullscreenOpen,
                                enter = EnterTransition.None,
                                exit = fadeOut(MaterialTheme.motionScheme.defaultEffectsSpec())
                            ) {
                                LivePhotoSurface(
                                    videoId = asset.livePhotoVideoId.orEmpty(),
                                    baseUrl = baseUrl,
                                    isMuted = isMuted,
                                    onFinished = { isLivePhotoPlaying = false },
                                    corner = photoCorner(),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer { rotationZ = animatedRotation }
                                        .rotateLayout(config.rotationAngle)
                                )
                            }
                        }
                    }
                }

                if (config.isFullSize && !isFullSizeLoaded) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        // The preview stays visible underneath, so a thin ring rather than a filled loader.
                        WavyLoadingIndicator(size = 40.dp, delayed = true)
                    }
                }

                }

                // Outside the captured box: glass buttons sample that backdrop and must not be part of it.
                if ((config.showSizeIndicator || config.ownerName != null) && !isNext) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = 8.dp),
                        verticalArrangement = Arrangement.Top,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        AnimatedVisibility(
                            visible = !controlsHidden,
                            enter = controlsFadeIn() + controlsSlideIn { pastEdge(it, atTop = true) },
                            exit = controlsFadeOut() + controlsSlideOut { pastEdge(it, atTop = true) },
                            // First, so it measures the pill together with the shift past the corner buttons.
                            modifier = Modifier
                                .onSizeChanged { sizePillHeight = it.height }
                                .clearOfCornerButtons(topStartButtons, topEndButtons, fromTop = true) { buttonPresence.value }
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (config.ownerName != null) OwnerPill(config.ownerName, glassBackdrop, isOnCard = true)
                                if (config.showSizeIndicator) {
                                    GlassPill(formatSize(asset.exifInfo?.fileSizeInBytes ?: 0L), glassBackdrop, isOnCard = true)
                                }
                            }
                        }
                    }
                }

                if (asset.isLivePhoto && !isNext) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = 8.dp),
                        verticalArrangement = Arrangement.Bottom,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        AnimatedVisibility(
                            visible = !controlsHidden,
                            enter = controlsFadeIn() + controlsSlideIn { pastEdge(it, atTop = false) },
                            exit = controlsFadeOut() + controlsSlideOut { pastEdge(it, atTop = false) },
                            modifier = Modifier.clearOfCornerButtons(bottomStartButtons, bottomEndButtons, fromTop = false) { buttonPresence.value }
                        ) {
                            LivePhotoPill(glassBackdrop, onClick = { isLivePhotoPlaying = !isLivePhotoPlaying }, isOnCard = true)
                        }
                    }
                }

                ActionButtonsOverlay(
                    visible = !buttonsHidden,
                    isNext = isNext,
                    asset = asset,
                    config = config,
                    actions = actions,
                    isMuted = isMuted,
                    baseUrl = baseUrl,
                    context = context,
                    backdrop = glassBackdrop,
                    onToggleMuteWithIndicator = {
                        actions.onToggleMute()
                        showMuteIndicator = true
                    },
                    onOpenDetails = {
                        scope.launch {
                            panelProgress.animateTo(if (panelProgress.value > 0.5f) 0f else 1f, motionScheme.fastSpatialSpec())
                        }
                    },
                    onCornerSizeChanged = { pos, size ->
                        when (pos) {
                            IconPosition.TOP_LEFT -> topStartButtons = size
                            IconPosition.TOP_RIGHT -> topEndButtons = size
                            IconPosition.BOTTOM_LEFT -> bottomStartButtons = size
                            IconPosition.BOTTOM_RIGHT -> bottomEndButtons = size
                        }
                    }
                )

                if (!isNext) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(1f),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onSizeChanged { metadataHeightPx = it.height.toFloat() }
                                .offset {
                                    val yOffset = (metadataHeightPx * (1f - panelProgress.value)).toInt()
                                    IntOffset(0, yOffset)
                                }
                                .graphicsLayer {
                                    val stretch = if (metadataHeightPx > 0f) panelStretch.value / metadataHeightPx else 0f
                                    transformOrigin = TransformOrigin(0.5f, 1f)
                                    scaleY = 1f + stretch
                                }
                        ) {
                            MetadataPanel(
                                asset = asset,
                                albumNames = albumNames,
                                showAlbums = config.showAlbums,
                                backdrop = glassBackdrop,
                                onSaveDescription = { actions.saveDescription(asset.id, it) },
                                onRate = actions.onRate,
                                onEditPeople = actions.onEditPeople,
                                onClose = {
                                    scope.launch {
                                        offsetX.animateTo(
                                            0f,
                                            motionScheme.fastSpatialSpec()
                                        )
                                        panelProgress.animateTo(
                                            0f,
                                            motionScheme.fastSpatialSpec()
                                        )
                                    }
                                },
                                onDrag = { deltaY ->
                                    scope.launch {
                                        if (offsetX.value != 0f) {
                                            offsetX.snapTo(0f)
                                        }
                                        if (metadataHeightPx > 0f) {
                                            val pull = -deltaY
                                            val maxStretch = metadataHeightPx * 0.15f
                                            if (panelProgress.value >= 1f && (pull > 0f || panelStretch.value > 0f)) {
                                                // Past fully open: the panel follows the finger with growing resistance.
                                                val resist = (1f - panelStretch.value / maxStretch).coerceAtLeast(0f)
                                                val delta = if (pull > 0f) pull * 0.5f * resist else pull
                                                panelStretch.snapTo((panelStretch.value + delta).coerceIn(0f, maxStretch))
                                            } else {
                                                panelProgress.snapTo((panelProgress.value + pull / metadataHeightPx).coerceIn(0f, 1f))
                                            }
                                        }
                                    }
                                },
                                onDragEnd = { velocityY ->
                                    scope.launch {
                                        launch { panelStretch.animateTo(0f, motionScheme.fastSpatialSpec()) }
                                        if (offsetX.value != 0f) {
                                            offsetX.snapTo(0f)
                                        }
                                        val heightPx =
                                            if (metadataHeightPx > 0f) metadataHeightPx else maxHeightPx
                                        val progressVelocity =
                                            if (heightPx > 0f) -velocityY / heightPx else 0f

                                        val targetProgress = if (velocityY < -500f) {
                                            1f
                                        } else if (velocityY > 500f) {
                                            0f
                                        } else if (panelProgress.value >= 0.4f) {
                                            1f
                                        } else {
                                            0f
                                        }

                                        if (targetProgress == 1f && velocityY < -500f) {
                                            launch {
                                                panelStretch.animateTo(
                                                    0f,
                                                    spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
                                                    initialVelocity = (-velocityY * 0.6f).coerceAtMost(3000f)
                                                )
                                            }
                                        }
                                        panelProgress.animateTo(
                                            targetValue = targetProgress,
                                            initialVelocity = progressVelocity,
                                            animationSpec = motionScheme.fastSpatialSpec()
                                        )
                                    }
                                },
                                panelProgress = panelProgress.value,
                                maxHeightPx = metadataHeightPx
                            )
                        }
                    }

                    val currentX = offsetX.value
                    val currentY = offsetY.value

                    // Each badge keeps its usual spot unless a pill, pushed in by a row of corner buttons, reaches it: then 12dp past the pill.
                    val sizePillBottom = if ((config.showSizeIndicator || config.ownerName != null) && !controlsHidden) 8.dp + with(density) { sizePillHeight.toDp() } else 0.dp
                    val badgeTop = maxOf(60.dp, sizePillBottom + 12.dp)

                    val swipeDownAvailable = config.canUndo || config.swipeDownAction != SwipeAction.UNDO
                    if (swipeDownAvailable && !isEnteringFromBelow && currentY > abs(currentX)) {
                        IndicatorBadge(
                            stringResource(config.swipeDownAction.indicatorLabelRes),
                            config.swipeDownAction.indicatorColor(),
                            Alignment.TopCenter,
                            config.swipeDownAction.hapticType,
                            topPadding = badgeTop
                        ) { (currentY / 200f).coerceIn(0f, 1f) * 0.9f }
                    } else if (currentSwipeUp != SwipeAction.DETAILS && -currentY > abs(currentX)) {
                        IndicatorBadge(
                            stringResource(config.swipeUpAction.indicatorLabelRes),
                            config.swipeUpAction.indicatorColor(),
                            Alignment.TopCenter,
                            config.swipeUpAction.hapticType,
                            topPadding = badgeTop
                        ) { (-currentY / 200f).coerceIn(0f, 1f) * 0.9f }
                    } else if (currentX > 0f) {
                        IndicatorBadge(
                            stringResource(config.swipeRightAction.indicatorLabelRes),
                            config.swipeRightAction.indicatorColor(),
                            Alignment.TopStart,
                            config.swipeRightAction.hapticType,
                            topPadding = badgeTop
                        ) { (currentX / 200f).coerceIn(0f, 1f) * 0.9f }
                    } else if (currentX < 0f) {
                        IndicatorBadge(
                            stringResource(config.swipeLeftAction.indicatorLabelRes),
                            config.swipeLeftAction.indicatorColor(),
                            Alignment.TopEnd,
                            config.swipeLeftAction.hapticType,
                            topPadding = badgeTop
                        ) { (-currentX / 200f).coerceIn(0f, 1f) * 0.9f }
                    }
                }

                // Mute/Unmute popup indicator, styled like SharedVideoPlayer's pause overlay.
                androidx.compose.animation.AnimatedVisibility(
                    visible = showMuteIndicator,
                    enter = fadeIn(MaterialTheme.motionScheme.slowEffectsSpec()) + scaleIn(MaterialTheme.motionScheme.defaultSpatialSpec(), initialScale = 0.8f),
                    exit = fadeOut(MaterialTheme.motionScheme.slowEffectsSpec()) + scaleOut(MaterialTheme.motionScheme.defaultSpatialSpec(), targetScale = 1.2f),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Box(
                        modifier = Modifier
                            .requiredSize(64.dp)
                            .badgeSurface(glassBackdrop, CircleShape, isOnCard = true),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = null,
                            tint = badgeContentColor(isOnCard = true).copy(alpha = 0.9f),
                            modifier = Modifier.requiredSize(32.dp)
                        )
                    }
                }

                // Fade the card behind by covering it with the screen background; fading the Card itself
                // would clip or show through its shadow.
                val fadeColor = MaterialTheme.colorScheme.background
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind { drawRect(fadeColor, alpha = 1f - animatedAlpha) }
                )
            }
        }
    }
}

/**
 * In the glass style, a red light at the edge a card is dragged towards to delete it. It gets brighter with the distance,
 * and goes out while the card flies off: a card stays until the next one is ready, and the light would stay on with it.
 * [offset] is where the card is, [flungFrom] where it was let go of, and [isDelete] whether letting go on that side deletes.
 */
@Composable
private fun Modifier.deleteLight(offset: () -> Offset, flungFrom: () -> Float?, isDelete: (Float) -> Boolean): Modifier {
    if (!isGlass()) return this
    val color = SwipeAction.DELETE.indicatorColor()
    val sidePadding = deckHorizontalPadding()
    return drawWithContent {
        drawContent()
        val (x, y) = offset()
        if (x != 0f && abs(x) >= abs(y) && isDelete(x)) {
            val strength = deleteLightStrength(x, flungFrom()) * DeleteLightAlpha
            val edge = if (x < 0f) -sidePadding.toPx() else size.width + sidePadding.toPx()
            val center = Offset(edge, size.height * 0.45f)
            val radius = size.width * 0.6f
            val light = Brush.radialGradient(
                0f to color.copy(alpha = strength),
                0.5f to color.copy(alpha = strength * 0.36f),
                1f to color.copy(alpha = 0f),
                center = center,
                radius = radius
            )
            drawCircle(light, radius, center)
        }
    }
}

/** From 0 to 1, for a card at [x] that is still held, or was [flungFrom] somewhere and is on its way to [FlingDistance]. */
internal fun deleteLightStrength(x: Float, flungFrom: Float?): Float {
    val strength = (abs(x) / DeleteLightDistance).coerceAtMost(1f)
    if (flungFrom == null) return strength
    val way = FlingDistance - abs(flungFrom)
    if (way <= 0f) return 0f
    return strength * (1f - ((abs(x) - abs(flungFrom)) / way).coerceIn(0f, 1f))
}

// How far a card flies off sideways, in pixels.
internal const val FlingDistance = 1500f

// The drag, in pixels, after which letting go deletes.
private const val DeleteLightDistance = 250f
private const val DeleteLightAlpha = 0.5f
