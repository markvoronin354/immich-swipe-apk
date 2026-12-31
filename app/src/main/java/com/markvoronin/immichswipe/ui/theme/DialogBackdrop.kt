package com.markvoronin.immichswipe.ui.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider

private val BlurRadius = 16.dp

// The blur sets a dialog apart already, so the screen behind it is dimmed less than the usual 0.6.
internal const val BlurredDim = 0.45f

/** Blurs the page behind the glass dialogs open over it. */
@Stable
internal class DialogBackdrop {
    private val dialogs = mutableStateListOf<Any>()
    private var movingContents by mutableIntStateOf(0)

    val isBlurred: Boolean get() = dialogs.isNotEmpty() && movingContents == 0

    /** Whether the dialog [key] has nothing but the blurred page behind it. Another dialog behind it would be sharp. */
    fun isBlurredBehind(key: Any): Boolean = movingContents == 0 && (dialogs.isEmpty() || dialogs.first() === key)

    fun open(key: Any) {
        dialogs += key
    }

    fun close(key: Any) {
        dialogs -= key
    }

    /** While content is moving on the page, such as a video, the blur would have to be redone in every frame. */
    fun startMoving() {
        movingContents++
    }

    fun stopMoving() {
        movingContents--
    }
}

/** Set on an [AppPage]. */
internal val LocalDialogBackdrop = compositionLocalOf<DialogBackdrop?> { null }

/** Blurs this content while a dialog with a [dialogPane] is open over it. */
@Composable
internal fun Modifier.blurredBehindDialogs(backdrop: DialogBackdrop): Modifier {
    if (!isGlass() || !LocalBlurSupported.current) return this
    val amount = animateFloatAsState(
        targetValue = if (backdrop.isBlurred) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "dialogBlur"
    )
    return graphicsLayer {
        val radius = BlurRadius.toPx() * amount.value
        renderEffect = if (radius > 0.5f) BlurEffect(radius, radius, TileMode.Clamp) else null
    }
}

/** Keeps the page from being blurred while this is on it. For content that is redrawn all the time. */
@Composable
internal fun MovingContentEffect() {
    val backdrop = LocalDialogBackdrop.current ?: return
    DisposableEffect(backdrop) {
        backdrop.startMoving()
        onDispose { backdrop.stopMoving() }
    }
}

/**
 * In the glass style, draws the panel of a dialog and blurs the page behind it; does nothing in the other styles. The
 * panel's own container has to be see-through, see [paneContainerColor]. The blur goes away once it is no longer [isOpen].
 */
@Composable
internal fun Modifier.dialogPane(shape: Shape, isOpen: Boolean = true): Modifier {
    if (!isGlass()) return this
    return solidPane(shape, isBlurred = blurAndDimBehindDialog(isOpen))
}

/** [blurBehindDialog] for a dialog without a transition of its own, which also dims the page less once it is blurred. */
@Composable
internal fun blurAndDimBehindDialog(isOpen: Boolean = true): Boolean {
    val isBlurred = blurBehindDialog(isOpen)
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window
    if (isBlurred && isOpen) SideEffect { window?.setDimAmount(BlurredDim) }
    return isBlurred
}

/** Blurs the page behind a glass dialog while [isOpen]. Returns whether it is, or was until the dialog started to close. */
@Composable
internal fun blurBehindDialog(isOpen: Boolean = true): Boolean {
    val key = remember { Any() }
    val backdrop = LocalDialogBackdrop.current.takeIf { isGlass() && LocalBlurSupported.current } ?: return false
    if (isOpen) DisposableEffect(backdrop) {
        backdrop.open(key)
        onDispose { backdrop.close(key) }
    }
    return backdrop.isBlurredBehind(key)
}
