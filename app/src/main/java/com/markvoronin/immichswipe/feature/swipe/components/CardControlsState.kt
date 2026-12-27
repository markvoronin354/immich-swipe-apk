package com.markvoronin.immichswipe.feature.swipe.components

import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay

// How long the corner buttons stay after a tap or the last touch, unless the system's accessibility settings ask for longer.
private const val PeekMillis = 3000L

/**
 * Which of the controls on the swipe cards are hidden: the pills, and the buttons in the corners. Shared by every card, so
 * they stay as they are on the cards that follow.
 */
@Stable
class CardControlsState(allHidden: Boolean = false) {
    /** Set by a long press and kept after release; the next tap brings the controls back. */
    var allHidden by mutableStateOf(allHidden)
        private set

    /** Whether a tap has brought up the corner buttons, where they hide by themselves. */
    var isPeeking by mutableStateOf(false)
        private set

    /** Open details keep the buttons from hiding. */
    var isPanelOpen by mutableStateOf(false)

    private var isTouched by mutableStateOf(false)

    /** Whether the buttons stay for now, however long ago the tap was. */
    val isHeld: Boolean get() = isTouched || isPanelOpen

    /** Counted because a touch can be too short for [isHeld] to be seen changing. */
    var touches by mutableIntStateOf(0)
        private set

    /** Whether the corner buttons are hidden, on cards where they [hide by themselves][autoHide] or don't. */
    fun buttonsHidden(autoHide: Boolean): Boolean = allHidden || (autoHide && !isPeeking)

    fun hideAll() {
        allHidden = true
        isPeeking = false
    }

    fun showAll() {
        allHidden = false
        isPeeking = true
    }

    fun togglePeek() {
        isPeeking = !isPeeking
    }

    fun endPeek() {
        isPeeking = false
    }

    fun onTouch(isDown: Boolean) {
        isTouched = isDown
        if (isDown) touches++
    }

    companion object {
        val Saver = Saver<CardControlsState, Boolean>(save = { it.allHidden }, restore = { CardControlsState(it) })
    }
}

/** With [autoHide], the corner buttons go away again a few seconds after they were tapped up or last touched. */
@Composable
internal fun rememberCardControls(autoHide: Boolean): CardControlsState {
    val controls = rememberSaveable(saver = CardControlsState.Saver) { CardControlsState() }
    val accessibilityManager = LocalAccessibilityManager.current
    LaunchedEffect(autoHide, controls.isPeeking, controls.isHeld, controls.touches) {
        if (autoHide && controls.isPeeking && !controls.isHeld) {
            delay(
                accessibilityManager?.calculateRecommendedTimeoutMillis(
                    originalTimeoutMillis = PeekMillis,
                    containsIcons = true,
                    containsControls = true
                ) ?: PeekMillis
            )
            controls.endPeek()
        }
    }
    return controls
}

/** Tells the [controls] about every touch, also those that a card or a button handles. */
internal fun Modifier.reportTouches(controls: CardControlsState): Modifier = pointerInput(controls) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        controls.onTouch(true)
        try {
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
            } while (event.changes.any { it.pressed })
        } finally {
            controls.onTouch(false)
        }
    }
}

/** Whether a screen reader like TalkBack is on, which only reaches what is on the screen. */
@Composable
internal fun isTouchExplorationOn(): Boolean {
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(AccessibilityManager::class.java) }
    val isOn by produceState(manager?.isTouchExplorationEnabled == true, manager) {
        val listener = AccessibilityManager.TouchExplorationStateChangeListener { value = it }
        manager?.addTouchExplorationStateChangeListener(listener)
        awaitDispose { manager?.removeTouchExplorationStateChangeListener(listener) }
    }
    return isOn
}
