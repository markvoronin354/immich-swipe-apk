package com.markvoronin.immichswipe.feature.home.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.markvoronin.immichswipe.R
import com.markvoronin.immichswipe.core.WHATS_NEW_RELEASE
import com.markvoronin.immichswipe.feature.common.AppButton
import com.markvoronin.immichswipe.feature.common.COOKIE_TURN_MILLIS
import com.markvoronin.immichswipe.feature.common.DialogPanel
import com.markvoronin.immichswipe.feature.common.cascadeIn
import com.markvoronin.immichswipe.feature.common.rememberCascadeProgress
import com.markvoronin.immichswipe.feature.settings.components.verticalFadingEdges
import com.markvoronin.immichswipe.ui.theme.blurAndDimBehindDialog
import kotlin.math.abs
import kotlinx.coroutines.launch

private val MaxPaneWidth = 520.dp
private const val MAX_PANE_HEIGHT = 0.85f

// What is left on each side of the centered pane, for the ones beside it to peek in.
private val PeekRoom = 36.dp
private val PaneGap = 12.dp

// Around each pane, inside the layer that moves it: a translucent layer cuts off the shadows outside its bounds.
private val ShadowRoom = 24.dp

// How a pane beside the centered one looks.
private const val SIDE_SCALE = 0.82f
private const val SIDE_ALPHA = 0.55f
private const val SIDE_DIM = 0.4f
private val SideDrop = 56.dp

// How far the past panes slide when they join the newest one.
private val JoinDistance = 48.dp

/**
 * What the last big update brought; [withPastNews], swiping leads back to the releases before it. Without, only after
 * tapping a button. [onChooseStyle] leads to the settings, for its new app styles.
 */
@Composable
fun WhatsNewPopup(withPastNews: Boolean, onChooseStyle: () -> Unit, onClose: () -> Unit) {
    // After an update, notes newer than the ones that made it pop up are left out.
    val releases = remember(withPastNews) {
        if (withPastNews) AllReleaseNotes else AllReleaseNotes.dropWhile { it.version != WHATS_NEW_RELEASE }
    }
    var showsPast by rememberSaveable { mutableStateOf(withPastNews) }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        NewsCarousel(releases, showsPast, onShowPast = { showsPast = true }, onChooseStyle, onClose)
    }
}

/**
 * A pane for each of the [releases], with the newest on the right. They grow and rise as they get to the center. Until it
 * [showsPast] ones, the newest is on its own.
 */
@Composable
private fun NewsCarousel(
    releases: List<ReleaseNotes>,
    showsPast: Boolean,
    onShowPast: () -> Unit,
    onChooseStyle: () -> Unit,
    onClose: () -> Unit
) {
    val isBlurredBehind = blurAndDimBehindDialog()
    val pagerState = rememberPagerState { if (showsPast) releases.size else 1 }
    // The first frames with a past pane take long, which would swallow the start of its animation.
    val hasPastJoined by produceState(initialValue = showsPast, showsPast) {
        repeat(3) { withFrameNanos {} }
        value = showsPast
    }
    val pastProgress = animateFloatAsState(
        targetValue = if (hasPastJoined) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.slowSpatialSpec(),
        label = "pastNews"
    )
    val scope = rememberCoroutineScope()
    val currentOnClose by rememberUpdatedState(onClose)

    // It fills the window, so the taps beside the panes have to close it here.
    BoxWithConstraints(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { currentOnClose() } }) {
        val paneWidth = minOf(MaxPaneWidth, maxWidth - PeekRoom * 2)
        val maxPaneHeight = maxHeight * MAX_PANE_HEIGHT
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = (maxWidth - paneWidth) / 2 - ShadowRoom),
            pageSpacing = PaneGap - ShadowRoom * 2,
            // The newest is the first page, so that it stays where it is when the past ones join it on the left.
            reverseLayout = true,
            flingBehavior = PagerDefaults.flingBehavior(
                state = pagerState,
                snapAnimationSpec = MaterialTheme.motionScheme.defaultSpatialSpec()
            )
        ) { page ->
            // Only when the popup opens: panes that are swiped to should be there already.
            val cascades = remember { page == 0 && pagerState.currentPage == 0 && !pagerState.isScrollInProgress }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (page == 0) Modifier else Modifier.joiningFromTheLeft { pastProgress.value })
                    .risingToCenter(pagerState, page, fades = isBlurredBehind)
                    .padding(ShadowRoom),
                contentAlignment = Alignment.Center
            ) {
                DialogPanel(
                    isBlurredBehind = isBlurredBehind,
                    modifier = Modifier
                        .heightIn(max = maxPaneHeight)
                        .fillMaxWidth()
                        .pointerInput(page) {
                            detectTapGestures { if (page != pagerState.currentPage) scope.launch { pagerState.animateScrollToPage(page) } }
                        }
                ) {
                    Box(if (isBlurredBehind) Modifier else Modifier.dimmedBesideCenter(pagerState, page)) {
                        NewsPane(releases[page], cascades, offersPast = !hasPastJoined, onShowPast, onChooseStyle, onClose)
                    }
                }
            }
        }
    }
}

/** Slides and fades in a pane that wasn't there before, with the [progress] of that. */
private fun Modifier.joiningFromTheLeft(progress: () -> Float): Modifier = graphicsLayer {
    translationX = -JoinDistance.toPx() * (1f - progress())
    // Never quite 0, which would put off drawing it for the first time, a long frame, until it moves.
    alpha = progress().coerceIn(0.01f, 1f)
}

/** Makes a pane small and low beside the center, and faint if it [fades], and lets it grow and rise on its way there. */
private fun Modifier.risingToCenter(pagerState: PagerState, page: Int, fades: Boolean): Modifier = graphicsLayer {
    // Positive for the panes on the left, which are older.
    val offset = pagerState.getOffsetDistanceInPages(page).coerceIn(-1f, 1f)
    val distance = abs(offset)
    // Shrinks towards the center, so that the panes beside it don't draw back from the edge of the screen.
    transformOrigin = TransformOrigin(pivotFractionX = 0.5f + offset / 2, pivotFractionY = 0.5f)
    scaleX = lerp(1f, SIDE_SCALE, distance)
    scaleY = scaleX
    translationY = SideDrop.toPx() * distance
    if (fades) alpha = lerp(1f, SIDE_ALPHA, distance)
}

/** Darkens a pane beside the center. Instead of fading it, which would show the sharp page through it. */
private fun Modifier.dimmedBesideCenter(pagerState: PagerState, page: Int): Modifier = drawWithContent {
    drawContent()
    val distance = abs(pagerState.getOffsetDistanceInPages(page)).coerceAtMost(1f)
    drawRect(Color.Black, alpha = SIDE_DIM * distance)
}

/** What a pane says about one release. With [cascades], its rows come in one after the other. */
@Composable
private fun NewsPane(
    notes: ReleaseNotes,
    cascades: Boolean,
    offersPast: Boolean,
    onShowPast: () -> Unit,
    onChooseStyle: () -> Unit,
    onClose: () -> Unit
) {
    Column(modifier = Modifier.padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = stringResource(R.string.whats_new_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp).semantics { heading() }
        )
        Text(
            text = stringResource(R.string.whats_new_version, notes.version),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        val scrollState = rememberScrollState()
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalFadingEdges(scrollState, length = 24.dp)
                .verticalScroll(scrollState)
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            notes.items.forEachIndexed { index, item -> NewsRow(item, index, cascades, onChooseStyle) }
            var index = notes.items.size
            notes.updates.forEach { update ->
                Text(
                    text = stringResource(R.string.whats_new_version, update.version),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.then(if (cascades) Modifier.cascadeIn(index) else Modifier).semantics { heading() }
                )
                update.items.forEach { NewsRow(it, index++, cascades, onChooseStyle) }
            }
        }

        AppButton(onClick = onClose, modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
            Text(stringResource(R.string.whats_new_close), fontWeight = FontWeight.SemiBold)
        }
        AnimatedVisibility(visible = offersPast) {
            TextButton(onClick = onShowPast, modifier = Modifier.padding(top = 4.dp)) {
                Text(stringResource(R.string.whats_new_past))
            }
        }
    }
}

@Composable
private fun NewsRow(item: NewsItem, index: Int, cascades: Boolean, onChooseStyle: () -> Unit) {
    val badgeProgress = if (cascades) rememberCascadeProgress(index, COOKIE_TURN_MILLIS) else null
    Row(
        modifier = Modifier.fillMaxWidth().then(if (cascades) Modifier.cascadeIn(index) else Modifier),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        CookieBadge(
            icon = item.icon,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            progress = { badgeProgress?.value ?: 1f }
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(item.title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                text = stringResource(item.text),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (item.leadsToStyles) {
                // Without padding at the sides, so that it lines up with the text above.
                TextButton(onClick = onChooseStyle, contentPadding = PaddingValues(vertical = 8.dp)) {
                    Text(stringResource(R.string.whats_new_styles_action))
                }
            }
        }
    }
}
