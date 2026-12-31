package com.markvoronin.immichswipe.feature.home.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.markvoronin.immichswipe.feature.swipe.components.ramp

private const val GROW_MILLIS = 240
private const val REVEAL_MILLIS = 220
private const val GLASS_MILLIS = 260

// Settles only briefly: the panel is empty by then, and the settings wait for it to cover the screen.
private val GrowEasing = CubicBezierEasing(0.3f, 0f, 0.5f, 1f)

// How far below their place the settings start.
private val SettingsRise = 24.dp

// How much bigger a glass popup gets while it fades away.
private const val GLASS_GROWTH = 0.08f

/**
 * Turns the profile popup into the settings page: its panel grows over the screen, the page changes behind it, and the
 * panel fades from the settings. A glass panel can't hide that change, so it grows a little and fades while the pages do.
 * Runs once; every popup gets its own.
 */
@Stable
class PopupToSettings {
    var isRunning by mutableStateOf(false)
        private set

    /** Whether the panel covers the whole screen, or did until it faded from the settings. */
    var isCovering by mutableStateOf(false)
        private set

    private val growth = Animatable(0f)
    private val panelAlpha = Animatable(1f)

    /** Where the popup is in its window, which covers the screen. */
    internal var popupBounds by mutableStateOf<Rect?>(null)

    internal val progress: Float get() = growth.value

    internal suspend fun run(isGlass: Boolean, openSettings: () -> Unit) {
        if (isRunning) return
        isRunning = true
        if (isGlass) {
            openSettings()
            awaitSettings()
            growth.animateTo(1f, tween(GLASS_MILLIS, easing = FastOutSlowInEasing))
        } else {
            growth.animateTo(1f, tween(GROW_MILLIS, easing = GrowEasing))
            isCovering = true
            openSettings()
            awaitSettings()
            panelAlpha.animateTo(0f, tween(REVEAL_MILLIS, easing = LinearOutSlowInEasing))
        }
    }

    // The first frame of the settings is their slowest: the popup starts to fade after it, instead of skipping ahead.
    private suspend fun awaitSettings() = repeat(2) { withFrameNanos { } }

    /** On the popup's window: draws the panel, from the popup's size and [popupColor] to the screen's and [pageColor]. */
    internal fun Modifier.growingPanel(popupColor: Color, pageColor: Color, corner: Dp): Modifier = drawBehind {
        val popup = popupBounds ?: return@drawBehind
        val panel = lerp(popup, size.toRect(), progress)
        drawRoundRect(
            color = lerp(popupColor, pageColor, progress),
            topLeft = panel.topLeft,
            size = panel.size,
            cornerRadius = CornerRadius(lerp(corner.toPx(), 0f, progress)),
            alpha = panelAlpha.value
        )
    }

    /** On the popup's content, and its pane if it [isGlass]. */
    internal fun Modifier.leavingPopup(isGlass: Boolean): Modifier = graphicsLayer {
        if (isGlass) {
            // Gone before the settings are fully there, so their texts don't mix for long.
            alpha = 1f - ramp(progress, 0f, 0.6f)
            scaleX = 1f + GLASS_GROWTH * progress
            scaleY = scaleX
        } else {
            // Gone early, so it isn't left behind in the middle of the growing panel.
            alpha = 1f - ramp(progress, 0f, 0.6f)
        }
    }

    /** On the settings page. */
    internal fun Modifier.risingSettings(): Modifier = graphicsLayer {
        translationY = if (isCovering) SettingsRise.toPx() * panelAlpha.value else 0f
    }
}
