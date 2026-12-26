package com.markvoronin.immichswipe.feature.swipe.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.markvoronin.immichswipe.R
import com.markvoronin.immichswipe.core.SwipeAction
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.media3.exoplayer.ExoPlayer
import com.markvoronin.immichswipe.feature.swipe.SwipeUiState
import com.markvoronin.immichswipe.feature.swipe.SwipeViewModel
import com.markvoronin.immichswipe.feature.tutorial.ProvideTutorialController
import com.markvoronin.immichswipe.feature.tutorial.TutorialController
import com.markvoronin.immichswipe.feature.tutorial.tutorialTarget
import com.markvoronin.immichswipe.ui.theme.LocalPageBackdrop
import com.markvoronin.immichswipe.ui.theme.pageBackground

@Composable
fun SwipeScreenContent(
    uiState: SwipeUiState,
    viewModel: SwipeViewModel,
    sharedPlayer: ExoPlayer,
    tutorialController: TutorialController,
    summaryTransition: SummaryTransition,
    showSortMenu: Boolean,
    onSortMenuToggle: (Boolean) -> Unit,
    topCardSwipeOffset: Float,
    onTopCardSwipeOffsetChanged: (Float) -> Unit,
    onCardBoundsChanged: (Rect) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val albumDrop = remember { AlbumDropState() }
    val counterFlights = remember { CounterFlightState() }
    val pageBackdrop = LocalPageBackdrop.current
    val showsPhotos = uiState.currentIndex < uiState.assets.size
    LaunchedEffect(showsPhotos) { if (!showsPhotos) pageBackdrop?.image = null }
    DisposableEffect(pageBackdrop) { onDispose { pageBackdrop?.image = null } }
    ProvideTutorialController(tutorialController) {
        Box(modifier = modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.fillMaxSize().pageBackground(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(modifier = Modifier.tutorialTarget("swipe_header", tutorialController)) {
                    SwipeHeader(
                        uiState = uiState,
                        counterFlights = counterFlights,
                        summaryTransition = summaryTransition,
                        onSummaryClick = {
                            summaryTransition.startFrom(summaryTransition.pill)
                            viewModel.toggleSummary(visible = true)
                        },
                        horizontalPadding = toolbarHorizontalPadding(uiState.showSwipeButtons)
                    )
                }

                val chevronRotation by animateFloatAsState(
                    targetValue = if (uiState.showTimeline) 0f else 180f,
                    animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                    label = "TimelineChevron"
                )
                val chevronColor = MaterialTheme.colorScheme.onSurfaceVariant
                val chevronDescription = stringResource(R.string.settings_show_timeline_label)
                // The header's 2dp and the deck's 4dp are the rest of the gap above the card.
                Box(
                    modifier = Modifier
                        .width(96.dp)
                        .height(deckVerticalGap() - 6.dp)
                        .clip(MaterialTheme.shapes.extraLarge)
                        .semantics { contentDescription = chevronDescription }
                        .clickable(role = Role.Button) { viewModel.toggleTimeline() },
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(width = 28.dp, height = 7.dp).rotate(chevronRotation)) {
                        val strokeWidth = 2.5.dp.toPx()
                        val inset = strokeWidth / 2
                        val peak = Path().apply {
                            moveTo(inset, size.height - inset)
                            lineTo(size.width / 2, inset)
                            lineTo(size.width - inset, size.height - inset)
                        }
                        drawPath(
                            path = peak,
                            color = chevronColor,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }
                }

                val nextUnprocessedIndex = viewModel.getNextUnprocessedIndex(uiState)

                AnimatedVisibility(
                    visible = uiState.showTimeline,
                    enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) + expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()),
                    exit = fadeOut(MaterialTheme.motionScheme.defaultEffectsSpec()) + shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec())
                ) {
                    AssetTimeline(
                        assets = uiState.assets,
                        decisions = uiState.decisions,
                        currentIndex = uiState.currentIndex,
                        isFavorite = { uiState.isFavorite(it) },
                        isArchived = { uiState.isArchived(it) },
                        isLocked = { uiState.isLocked(it) },
                        onAssetClick = { viewModel.onMoveToAsset(it) },
                        baseUrl = uiState.baseUrl,
                        isBulkMode = uiState.isBulkDeleteMode || uiState.isBulkKeepMode,
                        bulkSelection = uiState.bulkSelection,
                        isBulkDelete = uiState.isBulkDeleteMode,
                        getRotation = { uiState.getRotation(it) },
                        swipeOffset = topCardSwipeOffset,
                        nextIndex = nextUnprocessedIndex
                    )
                }

                val cardFrame = with(LocalDensity.current) { cardFrameWidth().toPx() }
                SwipeCardDeck(
                    uiState = uiState,
                    viewModel = viewModel,
                    sharedPlayer = sharedPlayer,
                    albumDrop = albumDrop,
                    counterFlights = counterFlights,
                    summaryTransition = summaryTransition,
                    onTopCardSwipeOffsetChanged = onTopCardSwipeOffsetChanged,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = deckHorizontalPadding(), vertical = 4.dp)
                        .onPlaced { counterFlights.deck = it }
                        // The top card fills the deck, so inside its frame are the photo's bounds at rest.
                        .onGloballyPositioned {
                            albumDrop.deckOrigin = it.positionOnScreen()
                            onCardBoundsChanged(Rect(it.positionOnScreen(), it.size.toSize()).deflate(cardFrame))
                        }
                        .tutorialTarget("swipe_deck", tutorialController)
                        .zIndex(1f)
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .wrapContentHeight()
                        .navigationBarsPadding(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // The deck's 4dp are the rest of the gap below the card.
                    Spacer(Modifier.height(deckVerticalGap() - 4.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .tutorialTarget("swipe_actions", tutorialController)
                    ) {
                        SwipeActionBar(
                            uiState = uiState,
                            viewModel = viewModel,
                            counterFlights = counterFlights,
                            showSortMenu = showSortMenu,
                            onSortMenuToggle = onSortMenuToggle
                        )
                    }

                    Spacer(Modifier.height(30.dp))
                }
            }

            val stripModifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
            if (uiState.swipeDownAction == SwipeAction.RATING) {
                RatingDropStrip(
                    state = albumDrop,
                    currentRating = uiState.currentAsset?.exifInfo?.rating?.takeIf { it in 1..5 } ?: 0,
                    modifier = stripModifier
                )
            } else {
                AlbumDropStrip(
                    state = albumDrop,
                    albums = uiState.albumsForAddToAlbum,
                    baseUrl = uiState.baseUrl,
                    showMore = !uiState.showAddToAlbumButton,
                    modifier = stripModifier
                )
            }

            CounterFlightOverlay(state = counterFlights, baseUrl = uiState.baseUrl)
        }
    }
}
