package com.markvoronin.immichswipe.feature.swipe.components

import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.markvoronin.immichswipe.R
import com.markvoronin.immichswipe.feature.common.FavoriteIcon
import com.markvoronin.immichswipe.feature.common.VolumeIcon
import com.markvoronin.immichswipe.feature.common.bounce
import com.markvoronin.immichswipe.ui.theme.OnRoundPane
import com.markvoronin.immichswipe.ui.theme.isGlass
import com.markvoronin.immichswipe.ui.theme.viewerPane
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// Library-free glass look: dark scrim plus a rim highlight that is brightest on opposite corners.
// `backdrop` is unused; kept so call sites don't change.
@Suppress("UNUSED_PARAMETER")
internal fun Modifier.glassCircle(backdrop: Backdrop): Modifier = this
    .background(Color.Black.copy(alpha = 0.25f), CircleShape)
    .border(
        width = 1.dp,
        brush = Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0.5f), Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.35f))
        ),
        shape = CircleShape
    )

/** Height of the bottom action bar; VideoControls sits above it in fullscreen. */
internal val PreviewToolbarHeight = 64.dp

/** In landscape, a pane across the whole screen would leave the three actions far apart. */
private val GlassToolbarMaxWidth = 480.dp

/** Space between the bottom toolbar and the seekbar or size pill above it. */
internal val PreviewToolbarGap = 12.dp

/** Bottom inset of the floating toolbar, the same for photos and videos. */
internal fun previewToolbarBottom(isLandscape: Boolean): Dp = if (isLandscape) 12.dp else 24.dp

/** Top inset of the viewer's top bar; it spans this to 64dp below it. */
internal fun previewTopBarTop(isLandscape: Boolean): Dp = if (isLandscape) 8.dp else 40.dp

/** Shape of tile [index] in a connected group of [count]: fully rounded outer ends, nearly square inner corners. */
internal fun connectedTileShape(index: Int, count: Int, outer: Dp = 26.dp): RoundedCornerShape {
    val inner = 6.dp
    val start = if (index == 0) outer else inner
    val end = if (index == count - 1) outer else inner
    return RoundedCornerShape(topStart = start, bottomStart = start, topEnd = end, bottomEnd = end)
}

/** Gradients behind the containerless top and bottom controls, so they stay legible over bright media. */
@Composable
internal fun ViewerScrim(visible: Boolean) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(MaterialTheme.motionScheme.slowEffectsSpec()),
        exit = fadeOut(MaterialTheme.motionScheme.slowEffectsSpec())
    ) {
        val scrim = MaterialTheme.colorScheme.scrim
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(160.dp)
                    .background(Brush.verticalGradient(listOf(scrim.copy(alpha = 0.5f), Color.Transparent)))
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(280.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, scrim.copy(alpha = 0.6f))))
            )
        }
    }
}

/** The asset's date ("Nov 11", with the year if it isn't this year) and time, in the device's zone and clock format. */
@Composable
private fun rememberViewerDateTime(isoDate: String): Pair<String, String>? {
    val context = LocalContext.current
    val is24Hour = DateFormat.is24HourFormat(context)
    return remember(isoDate, is24Hour) {
        val dateTime = runCatching {
            OffsetDateTime.parse(isoDate).atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime()
        }.recoverCatching { LocalDateTime.parse(isoDate) }.getOrNull() ?: return@remember null
        val locale = Locale.getDefault()
        val datePattern = if (dateTime.year == LocalDate.now().year) "MMMd" else "MMMdyyyy"
        val date = dateTime.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, datePattern), locale))
        val time = dateTime.format(
            DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, if (is24Hour) "Hm" else "hm"), locale)
        )
        date to time
    }
}

/** A containerless bottom-bar action: icon over its label, or the icon alone when [showLabel] is off. */
@Composable
private fun LabeledAction(
    label: String,
    showLabel: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    icon: @Composable (contentDescription: String?) -> Unit
) {
    val contentColor by animateColorAsState(
        targetValue = LocalContentColor.current.copy(alpha = if (enabled) 1f else 0.38f),
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "ActionEnabled"
    )
    // Material's buttons have no long press of their own, so it is timed from the button's presses.
    val interactionSource = remember { MutableInteractionSource() }
    val haptic = LocalHapticFeedback.current
    val longPressTimeout = LocalViewConfiguration.current.longPressTimeoutMillis
    val currentOnLongClick by rememberUpdatedState(onLongClick)
    var wasLongPressed by remember { mutableStateOf(false) }
    LaunchedEffect(interactionSource) {
        interactionSource.interactions.collectLatest { interaction ->
            // Not on a release, whose click is still to be ignored.
            if (interaction is PressInteraction.Press || interaction is PressInteraction.Cancel) wasLongPressed = false
            if (interaction !is PressInteraction.Press || currentOnLongClick == null) return@collectLatest
            delay(longPressTimeout)
            wasLongPressed = true
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            currentOnLongClick?.invoke()
        }
    }
    TextButton(
        onClick = {
            if (wasLongPressed) wasLongPressed = false else onClick()
        },
        modifier = if (onLongClick == null) Modifier else Modifier.semantics {
            onLongClick {
                onLongClick()
                true
            }
        },
        interactionSource = interactionSource,
        enabled = enabled,
        shapes = ButtonDefaults.shapes(),
        colors = ButtonDefaults.textButtonColors(contentColor = contentColor, disabledContentColor = contentColor),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            icon(if (showLabel) null else label)
            AnimatedVisibility(
                visible = showLabel,
                enter = fadeIn(MaterialTheme.motionScheme.slowEffectsSpec()) + expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()),
                exit = fadeOut(MaterialTheme.motionScheme.slowEffectsSpec()) + shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec())
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

/**
 * The viewer's top and bottom bars. They have no containers, except in the glass style, where the photo in [backdrop] is
 * blurred behind them. It is null for a video.
 */
@Composable
fun PreviewControls(
    backdrop: Backdrop?,
    visible: Boolean,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onClose: () -> Unit,
    onUndo: (() -> Unit)? = null,
    isLandscape: Boolean,
    showMuteButton: Boolean,
    isMuted: Boolean,
    onToggleMute: () -> Unit,
    assetType: String,
    assetDate: String,
    showButtonLabels: Boolean = true,
    onShowInfo: () -> Unit = {},
    canUndo: Boolean = true,
    isFullSize: Boolean = false,
    onToggleFullSize: () -> Unit = {},
    isFullSizeLocked: Boolean = false,
    onToggleFullSizeLock: () -> Unit = {},
    supportsFullResolution: Boolean = false
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(MaterialTheme.motionScheme.slowEffectsSpec()),
        exit = fadeOut(MaterialTheme.motionScheme.slowEffectsSpec())
    ) {
        // The viewer is always black behind its scrims, so the controls are always light.
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            // Driven by taps rather than state, so moving to an already-favourite asset doesn't celebrate.
            val scope = rememberCoroutineScope()
            val motionScheme = MaterialTheme.motionScheme
            Box(modifier = Modifier.fillMaxSize()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(top = previewTopBarTop(isLandscape))
                        .padding(horizontal = if (isGlass()) 8.dp else 4.dp)
                        .height(64.dp)
                ) {
                    val roundPane = Modifier.viewerPane(backdrop, CircleShape)
                    OnRoundPane(roundPane) {
                        IconButton(onClick = onClose, shapes = IconButtonDefaults.shapes()) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.common_back)
                            )
                        }
                    }

                    val dateTime = rememberViewerDateTime(assetDate)
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        if (dateTime != null) Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = if (isGlass()) {
                                Modifier.viewerPane(backdrop, CircleShape).padding(horizontal = 20.dp, vertical = 2.dp)
                            } else {
                                Modifier
                            }
                        ) {
                            Text(
                                text = dateTime.first,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = dateTime.second,
                                style = MaterialTheme.typography.bodySmall,
                                color = LocalContentColor.current.copy(alpha = if (isGlass()) 1f else 0.8f),
                                maxLines = 1
                            )
                        }
                    }

                    OnRoundPane(roundPane) {
                        IconButton(onClick = onShowInfo, shapes = IconButtonDefaults.shapes()) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = stringResource(R.string.cd_asset_info)
                            )
                        }
                    }
                }

                // Three fixed slots, so the buttons stay put when a photo gives way to a video; the mute slot is used for video mute,
                // and for full-resolution toggle on photo assets.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = previewToolbarBottom(isLandscape))
                        .then(if (isGlass()) Modifier.padding(horizontal = 16.dp).widthIn(max = GlassToolbarMaxWidth) else Modifier)
                        .fillMaxWidth()
                        .height(PreviewToolbarHeight)
                        .viewerPane(backdrop, CircleShape)
                ) {
                    val slot = Modifier.weight(1f)
                    Box(slot, contentAlignment = Alignment.Center) {
                        if (onUndo != null) {
                            // The arrow winds back a full turn, like rewinding, against the way it points in RTL too.
                            val undoScale = remember { Animatable(1f) }
                            val undoSpin = remember { Animatable(0f) }
                            val undoDirection = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 1f else -1f
                            LabeledAction(
                                label = stringResource(R.string.swipe_undo),
                                showLabel = showButtonLabels,
                                enabled = canUndo,
                                onClick = {
                                    scope.bounce(undoScale, motionScheme)
                                    scope.launch {
                                        undoSpin.snapTo(0f)
                                        undoSpin.animateTo(360f, motionScheme.defaultSpatialSpec())
                                    }
                                    onUndo()
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Undo,
                                    contentDescription = it,
                                    modifier = Modifier.graphicsLayer {
                                        scaleX = undoScale.value
                                        scaleY = undoScale.value
                                        rotationZ = undoSpin.value * undoDirection
                                    }
                                )
                            }
                        }
                    }

                    val favoriteScale = remember { Animatable(1f) }
                    val favoriteBurst = remember { Animatable(1f) }
                    Box(slot, contentAlignment = Alignment.Center) {
                        LabeledAction(
                            label = stringResource(R.string.swipe_label_favorite),
                            showLabel = showButtonLabels,
                            onClick = {
                                scope.bounce(favoriteScale, motionScheme)
                                if (!isFavorite) scope.launch {
                                    favoriteBurst.snapTo(0f)
                                    favoriteBurst.animateTo(1f, motionScheme.slowSpatialSpec())
                                }
                                onToggleFavorite()
                            }
                        ) { FavoriteIcon(isFavorite, { favoriteScale.value }, { favoriteBurst.value }, it) }
                    }

                    Box(slot, contentAlignment = Alignment.Center) {
                        val muteScale = remember { Animatable(1f) }
                        val fullSizeScale = remember { Animatable(1f) }
                        androidx.compose.animation.AnimatedVisibility(
                            visible = showMuteButton && assetType == "VIDEO",
                            enter = fadeIn(motionScheme.defaultEffectsSpec()) + scaleIn(motionScheme.defaultSpatialSpec(), initialScale = 0.6f),
                            exit = fadeOut(motionScheme.defaultEffectsSpec()) + scaleOut(motionScheme.defaultSpatialSpec(), targetScale = 0.6f)
                        ) {
                            LabeledAction(
                                label = stringResource(if (isMuted) R.string.cd_unmute else R.string.cd_mute),
                                showLabel = showButtonLabels,
                                onClick = {
                                    scope.bounce(muteScale, motionScheme)
                                    onToggleMute()
                                }
                            ) { VolumeIcon(isMuted, { muteScale.value }, it) }
                        }

                        androidx.compose.animation.AnimatedVisibility(
                            visible = assetType != "VIDEO" && supportsFullResolution,
                            enter = fadeIn(motionScheme.defaultEffectsSpec()) + scaleIn(motionScheme.defaultSpatialSpec(), initialScale = 0.6f),
                            exit = fadeOut(motionScheme.defaultEffectsSpec()) + scaleOut(motionScheme.defaultSpatialSpec(), targetScale = 0.6f)
                        ) {
                            LabeledAction(
                                label = stringResource(R.string.cd_full_size),
                                showLabel = showButtonLabels,
                                onClick = {
                                    scope.bounce(fullSizeScale, motionScheme)
                                    onToggleFullSize()
                                },
                                onLongClick = {
                                    scope.bounce(fullSizeScale, motionScheme)
                                    onToggleFullSizeLock()
                                }
                            ) {
                                FullSizeIcon(
                                    isFullSize = isFullSize,
                                    isLocked = isFullSizeLocked,
                                    contentDescription = it,
                                    modifier = Modifier.graphicsLayer {
                                        scaleX = fullSizeScale.value
                                        scaleY = fullSizeScale.value
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
