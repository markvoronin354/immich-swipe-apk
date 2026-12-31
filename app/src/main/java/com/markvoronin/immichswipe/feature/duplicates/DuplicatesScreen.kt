@file:Suppress("FunctionName")

package com.markvoronin.immichswipe.feature.duplicates

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.snapping.SnapLayoutInfoProvider
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.snapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.ImageSearch
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import com.markvoronin.immichswipe.R
import com.markvoronin.immichswipe.core.PlaybackBehavior
import com.markvoronin.immichswipe.domain.model.Asset
import com.markvoronin.immichswipe.feature.common.AppAlertDialog
import com.markvoronin.immichswipe.feature.common.AppDropdownMenu
import com.markvoronin.immichswipe.feature.common.CascadeClock
import com.markvoronin.immichswipe.feature.common.SolidShapeLoadingIndicator
import com.markvoronin.immichswipe.feature.common.cascadeIn
import com.markvoronin.immichswipe.feature.duplicates.components.ClusterCardChromeHeight
import com.markvoronin.immichswipe.feature.duplicates.components.ClusterCardPadding
import com.markvoronin.immichswipe.feature.duplicates.components.ClusterPhotoGap
import com.markvoronin.immichswipe.feature.duplicates.components.DuplicateClusterCard
import com.markvoronin.immichswipe.feature.duplicates.components.FullScreenPreviewData
import com.markvoronin.immichswipe.feature.duplicates.components.FullScreenPreviewModal
import com.markvoronin.immichswipe.feature.duplicates.components.InstagramZoomOverlay
import com.markvoronin.immichswipe.feature.duplicates.components.ZoomData
import com.markvoronin.immichswipe.feature.duplicates.components.formatSizeStr
import com.markvoronin.immichswipe.feature.settings.components.verticalFadingEdges
import com.markvoronin.immichswipe.feature.swipe.components.ActionTile
import com.markvoronin.immichswipe.feature.swipe.components.CountBadge
import com.markvoronin.immichswipe.feature.swipe.components.RemainingInfo
import com.markvoronin.immichswipe.feature.swipe.components.SortOptionGroup
import com.markvoronin.immichswipe.feature.swipe.components.SortPopupItem
import com.markvoronin.immichswipe.feature.swipe.components.actionBarBackground
import com.markvoronin.immichswipe.feature.swipe.components.checkedWidthFactor
import com.markvoronin.immichswipe.feature.swipe.components.connectedTileShape
import com.markvoronin.immichswipe.feature.swipe.utils.MaterialGreen
import com.markvoronin.immichswipe.feature.swipe.utils.MaterialRed
import com.markvoronin.immichswipe.feature.tutorial.LocalTutorialController
import com.markvoronin.immichswipe.feature.tutorial.ProvideTutorialController
import com.markvoronin.immichswipe.feature.tutorial.TooltipPlacement
import com.markvoronin.immichswipe.feature.tutorial.TutorialPhase
import com.markvoronin.immichswipe.feature.tutorial.TutorialStep
import com.markvoronin.immichswipe.feature.tutorial.rememberTutorialController
import com.markvoronin.immichswipe.feature.tutorial.tutorialTarget
import com.markvoronin.immichswipe.ui.theme.ReliefDepth
import com.markvoronin.immichswipe.ui.theme.dialogPane
import com.markvoronin.immichswipe.ui.theme.errorFill
import com.markvoronin.immichswipe.ui.theme.paneContainerColor
import com.markvoronin.immichswipe.ui.theme.pressed
import com.markvoronin.immichswipe.ui.theme.raised
import com.markvoronin.immichswipe.ui.theme.raisedBackground
import com.markvoronin.immichswipe.ui.theme.reliefContainerColor
import com.markvoronin.immichswipe.ui.theme.reliefLayer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DuplicatesScreen(
    viewModel: DuplicatesViewModel,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsState()
    var activeZoomData by remember { mutableStateOf<ZoomData?>(null) }
    // On-screen bounds of every composed grid thumbnail, keyed by asset id, for the screen-wide pinch-to-peek.
    val thumbnailBounds = remember { mutableMapOf<String, Pair<Asset, Rect>>() }
    var fullScreenPreviewData by remember { mutableStateOf<FullScreenPreviewData?>(null) }
    var activeClusterIndex by remember { mutableIntStateOf(0) }
    var deepAnalyzeTarget by remember { mutableStateOf<DuplicateClusterUiModel?>(null) }
    var listBottomPx by remember { mutableFloatStateOf(0f) }
    var bottomBarTopPx by remember { mutableFloatStateOf(0f) }
    // how far the bottom bar covers the list; 0 when the list already ends above the bar
    val bottomBarHeightPx = (listBottomPx - bottomBarTopPx).coerceAtLeast(0f)
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val screenContext = LocalContext.current
    LaunchedEffect(Unit) {
        viewModel.analysisFailedSignal.collect {
            Toast.makeText(screenContext, R.string.duplicates_ai_failed, Toast.LENGTH_LONG).show()
        }
    }
    var rootWindowOffset by remember { mutableStateOf(Offset.Zero) }

    val tutorialController = LocalTutorialController.current
        ?: rememberTutorialController()

    val duplicatesTutorialSteps = remember {
        listOf(
            TutorialStep(
                id = "clusters",
                titleRes = R.string.tutorial_duplicates_clusters_title,
                descriptionRes = R.string.tutorial_duplicates_clusters_desc,
                targetKey = "dup_cluster",
                placement = TooltipPlacement.TOP
            ),
            TutorialStep(
                id = "selection",
                titleRes = R.string.tutorial_duplicates_selection_title,
                descriptionRes = R.string.tutorial_duplicates_selection_desc,
                targetKey = "dup_photos",
                placement = TooltipPlacement.TOP
            ),
            TutorialStep(
                id = "action",
                titleRes = R.string.tutorial_duplicates_action_title,
                descriptionRes = R.string.tutorial_duplicates_action_desc,
                targetKey = "dup_delete",
                placement = TooltipPlacement.BOTTOM
            )
        )
    }

    val navTransition = LocalNavAnimatedContentScope.current.transition
    LaunchedEffect(uiState.hasCompletedDuplicatesTutorial, uiState.isLoading) {
        if (!uiState.hasCompletedDuplicatesTutorial && !uiState.isLoading) {
            // The flying album name draws above everything, the tutorial included, until the slide-in settles.
            snapshotFlow { navTransition.currentState == EnterExitState.Visible }.first { it }
            tutorialController.startTutorial(
                phase = TutorialPhase.DUPLICATES,
                steps = duplicatesTutorialSteps,
                onComplete = { viewModel.completeDuplicatesTutorial() }
            )
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if ((tutorialController.phase == TutorialPhase.DUPLICATES) && tutorialController.isVisible) {
                tutorialController.dismissTutorial()
            }
        }
    }

    val totalAssetsCount = remember(uiState.clusters) {
        uiState.clusters.sumOf { it.assets.size }
    }

    val itemsToKeep = remember(uiState.decisions, uiState.clusters) {
        val keepAssetIds = uiState.decisions.filterValues { it == DuplicateDecision.KEEP }.keys
        uiState.clusters.flatMap { it.assets }.filter { it.id in keepAssetIds }
    }
    val keepCount = itemsToKeep.size

    val itemsToDelete = remember(uiState.decisions, uiState.clusters) {
        val deleteAssetIds = uiState.decisions.filterValues { it == DuplicateDecision.DELETE }.keys
        uiState.clusters.flatMap { it.assets }.filter { it.id in deleteAssetIds }
    }
    val deleteCount = itemsToDelete.size
    val deleteBytes = itemsToDelete.sumOf { it.exifInfo?.fileSizeInBytes ?: 0L }

    val decidedCount = keepCount + deleteCount
    val remainingCount = (totalAssetsCount - decidedCount).coerceAtLeast(0)
    val progress = if (totalAssetsCount > 0) decidedCount.toFloat() / totalAssetsCount.toFloat() else 0f

    val visibleClusters = remember(uiState.clusters, uiState.undecidedOnlyIds) { uiState.visibleClusters }
    LaunchedEffect(uiState.undecidedOnlyIds) {
        if (uiState.undecidedOnlyIds != null) listState.scrollToItem(0)
    }
    // Set when an auto-select would touch groups that already have decisions; asks which groups to apply it to.
    var pendingAutoSelect by remember { mutableStateOf<AutoSelectMode?>(null) }

    ProvideTutorialController(tutorialController) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    rootWindowOffset = coords.positionInWindow()
                }
                .pinchToPeek(
                    thumbnails = thumbnailBounds,
                    windowOffset = { rootWindowOffset },
                    // A pinch can't start on the bottom bar, which covers the end of the list.
                    canStartAt = { point -> bottomBarTopPx <= 0f || point.y < bottomBarTopPx },
                    decisionOf = { asset -> uiState.decisions[asset.id] ?: DuplicateDecision.NONE },
                    onZoom = { zoomData -> activeZoomData = zoomData }
                )
        ) {
            val boxScope = this
            // The groups rise into place when they take the loader's place, but not when they were there from the start.
            val cascade = remember { CascadeClock(finished = !uiState.isLoading) }
            if (uiState.isLoading) {
                SolidShapeLoadingIndicator(modifier = Modifier.align(Alignment.Center), size = 48.dp)
            } else if (uiState.clusters.isEmpty()) {
                val motionScheme = MaterialTheme.motionScheme
                AnimatedVisibility(
                    visibleState = remember { MutableTransitionState(initialState = false).apply { targetState = true } },
                    enter = scaleIn(motionScheme.slowSpatialSpec(), initialScale = 0.6f) + fadeIn(motionScheme.defaultEffectsSpec()),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        // The duplicates collection's shape from the home list.
                        Box(
                            modifier = Modifier
                                .size(96.dp)
                                .raisedBackground(MaterialTheme.colorScheme.primaryContainer, MaterialShapes.Clover4Leaf.toShape()),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.DoneAll,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(44.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(24.dp))
                        Text(
                            text = stringResource(R.string.duplicates_none_found),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            } else {
                val context = LocalContext.current
                LaunchedEffect(cascade) { cascade.play() }
                Column(modifier = Modifier.fillMaxSize()) {
                    DuplicatesHeader(
                        keepCount = keepCount,
                        deleteCount = deleteCount,
                        remainingCount = remainingCount,
                        progress = progress,
                        onSummaryClick = {
                            if (deleteCount > 0) {
                                viewModel.toggleDeleteConfirmation(true)
                            } else {
                                Toast.makeText(context, R.string.swipe_no_deletions, Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.tutorialTarget("dup_delete", tutorialController).cascadeIn(cascade, 0)
                    )

                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .onGloballyPositioned { coords ->
                                listBottomPx = coords.positionInWindow().y + coords.size.height
                            }
                    ) {
                        val density = LocalDensity.current
                        val bottomBarHeightDp = with(density) { bottomBarHeightPx.toDp() }

                        val cardContentWidthDp = (maxWidth - 32.dp - ClusterCardPadding * 2).coerceAtLeast(100.dp)
                        val imageWidthDp = (cardContentWidthDp - ClusterPhotoGap) / 2f
                        val imageHeightDp = imageWidthDp / 0.75f
                        val computedCardHeightDp = (ClusterCardChromeHeight + imageHeightDp).coerceAtMost(maxHeight * 0.7f)

                        val clearHeightDp = (maxHeight - bottomBarHeightDp).coerceAtLeast(1.dp)
                        val verticalPadding = ((clearHeightDp - computedCardHeightDp) / 2f).coerceAtLeast(32.dp)

                        val snapLayoutInfoProvider = remember(listState) {
                            SnapLayoutInfoProvider(
                                lazyListState = listState,
                                snapPosition = SnapPosition.Start
                            )
                        }

                        // The default snap spring reuses the fling's leftover velocity and overshoots
                        // the target. A tween with a monotonic easing settles without passing it.
                        val decaySpec = rememberSplineBasedDecay<Float>()
                        val snapFlingBehavior = remember(snapLayoutInfoProvider, decaySpec) {
                            snapFlingBehavior(
                                snapLayoutInfoProvider = snapLayoutInfoProvider,
                                decayAnimationSpec = decaySpec,
                                snapAnimationSpec = tween(durationMillis = 350, easing = LinearOutSlowInEasing)
                            )
                        }

                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalFadingEdges(listState, length = 64.dp),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                top = verticalPadding,
                                end = 16.dp,
                                bottom = verticalPadding + bottomBarHeightDp
                            ),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            flingBehavior = snapFlingBehavior
                        ) {
                            itemsIndexed(visibleClusters, key = { _, item -> item.clusterId }) { index, cluster ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .cascadeIn(cascade, index + 1)
                                        .reliefLayer {
                                            val layoutInfo = listState.layoutInfo
                                            val beforePadding = layoutInfo.beforeContentPadding.toFloat()
                                            val viewportHeight = layoutInfo.viewportSize.height.toFloat()
                                            val clearHeight = (viewportHeight - bottomBarHeightPx).coerceAtLeast(1f)

                                            val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
                                            if (itemInfo != null) {
                                                val itemTop = itemInfo.offset.toFloat()
                                                val totalTravelDistance = (clearHeight - beforePadding).coerceAtLeast(1f)

                                                // item offsets exclude the content padding, so the snapped card sits at 0
                                                val distanceBelow = itemTop.coerceAtLeast(0f)
                                                val distanceAbove = (-itemTop).coerceAtLeast(0f)
                                                val distanceFromTarget = maxOf(distanceBelow, distanceAbove)

                                                val fraction = (distanceFromTarget / totalTravelDistance).coerceIn(0f, 1f)

                                                val scale = 1f - (fraction * 0.18f)
                                                val alpha = 1f - (fraction * 0.82f)

                                                scaleX = scale.coerceAtLeast(0.82f)
                                                scaleY = scale.coerceAtLeast(0.82f)
                                                this.alpha = alpha.coerceAtLeast(0.18f)
                                            }
                                        }
                                ) {
                                Box(
                                    modifier = if (index == 0) {
                                        Modifier.tutorialTarget("dup_cluster", tutorialController)
                                    } else Modifier
                                ) {
                                    DuplicateClusterCard(
                                        cluster = cluster,
                                        decisions = uiState.decisions,
                                        isFavorite = { uiState.isFavorite(it) },
                                        activeZoomAssetId = activeZoomData?.asset?.id,
                                        baseUrl = uiState.baseUrl,
                                        photosModifier = if (index == 0) Modifier.tutorialTarget("dup_photos", tutorialController) else Modifier,
                                        onDecisionToggle = { assetId -> viewModel.toggleDecision(assetId) },
                                        onKeepAll = { viewModel.setClusterDecisions(cluster, DuplicateDecision.KEEP) },
                                        onDeleteAll = { viewModel.setClusterDecisions(cluster, DuplicateDecision.DELETE) },
                                        onAnalyze = {
                                            if (uiState.skipDeepAnalyzeConfirmation) {
                                                viewModel.deepAnalyzeCluster(cluster)
                                            } else {
                                                deepAnalyzeTarget = cluster
                                            }
                                        },
                                        onAssetLongPress = { clickedAsset ->
                                            val clusterIdx = visibleClusters.indexOfFirst { it.clusterId == cluster.clusterId }.coerceAtLeast(0)
                                            val initialIdx = cluster.assets.indexOfFirst { it.id == clickedAsset.id }.coerceAtLeast(0)
                                            activeClusterIndex = clusterIdx
                                            fullScreenPreviewData = FullScreenPreviewData(
                                                cluster = cluster,
                                                initialIndex = initialIdx,
                                                clusters = visibleClusters,
                                                clusterIndex = clusterIdx
                                            )
                                        },
                                        onOpenFullScreen = {
                                            val clusterIdx = visibleClusters.indexOfFirst { it.clusterId == cluster.clusterId }.coerceAtLeast(0)
                                            activeClusterIndex = clusterIdx
                                            fullScreenPreviewData = FullScreenPreviewData(
                                                cluster = cluster,
                                                initialIndex = 0,
                                                clusters = visibleClusters,
                                                clusterIndex = clusterIdx
                                            )
                                        },
                                        onThumbnailBoundsChanged = { asset, bounds ->
                                            if (bounds == null) {
                                                thumbnailBounds.remove(asset.id)
                                            } else {
                                                thumbnailBounds[asset.id] = asset to bounds
                                                // Keep the peek anchored to its thumbnail if the list moves underneath it.
                                                val zoom = activeZoomData
                                                if (zoom != null && zoom.asset.id == asset.id && zoom.initialBounds != bounds) {
                                                    activeZoomData = zoom.copy(initialBounds = bounds)
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                DuplicatesBottomBar(
                    uiState = uiState,
                    undecidedOnly = uiState.undecidedOnlyIds != null,
                    canFilterUndecided = remainingCount > 0,
                    onToggleUndecidedOnly = { viewModel.toggleUndecidedOnly() },
                    onAutoSelect = { mode ->
                        if (uiState.clusters.any { uiState.hasDecisions(it) }) {
                            pendingAutoSelect = mode
                        } else {
                            viewModel.applyAutoSelect(mode, onlyUndecidedGroups = false)
                        }
                    },
                    modifier = with(boxScope) {
                        Modifier
                            .align(Alignment.BottomCenter)
                            .onGloballyPositioned { coords ->
                                bottomBarTopPx = coords.positionInWindow().y
                            }
                            // Inside, as the list makes room for where the bar ends up.
                            .cascadeIn(cascade, 3)
                    },
                    onSortOrderSelected = { newSortOrder ->
                        viewModel.setSortOrder(newSortOrder)
                        coroutineScope.launch {
                            val updatedState = viewModel.uiState.value
                            val updatedClusters = updatedState.visibleClusters
                            val targetIndex = updatedClusters.indexOfFirst { updatedState.hasUndecided(it) }.coerceAtLeast(0)

                            if (updatedClusters.isNotEmpty()) {
                                listState.animateScrollToItem(targetIndex, 0)
                            }
                        }
                    }
                )
            }

            InstagramZoomOverlay(
                zoomData = activeZoomData,
                isFavorite = activeZoomData?.let { uiState.isFavorite(it.asset) } ?: false,
                rootWindowOffset = rootWindowOffset,
                baseUrl = uiState.baseUrl,
                onDismiss = { activeZoomData = null }
            )

            FullScreenPreviewModal(
                previewData = fullScreenPreviewData,
                decisions = uiState.decisions,
                isFavorite = { uiState.isFavorite(it) },
                baseUrl = uiState.baseUrl,
                handleAudioFocus = uiState.playbackBehavior != PlaybackBehavior.IGNORE,
                loadAlbumNames = viewModel::loadAlbumNames,
                onDecisionChange = { assetId, decision -> viewModel.setDecision(assetId, decision) },
                onFavoriteToggle = { asset -> viewModel.toggleFavorite(asset) },
                onClusterChanged = { index ->
                    // Follow under the opaque viewer, so the photo has its thumbnail to shrink back into on close.
                    if (index != activeClusterIndex && index in visibleClusters.indices) {
                        coroutineScope.launch { listState.scrollToItem(index, 0) }
                    }
                    activeClusterIndex = index
                },
                thumbnailBounds = { assetId -> thumbnailBounds[assetId]?.second },
                onDismiss = { fullScreenPreviewData = null }
            )

            if (uiState.showResetConfirmation) {
                AppAlertDialog(
                    onDismissRequest = { viewModel.toggleResetConfirmation(false) },
                    icon = {
                        // Same gem shape and error color as the destructive settings dialogs.
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .raisedBackground(errorFill(), MaterialShapes.Gem.toShape()),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.RestartAlt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onError
                            )
                        }
                    },
                    title = {
                        Text(
                            text = stringResource(R.string.duplicates_reset_confirm_title),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    },
                    text = { Text(stringResource(R.string.duplicates_reset_confirm_msg)) },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                viewModel.toggleResetConfirmation(false)
                                viewModel.resetDecisions()
                            },
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                        ) {
                            Text(stringResource(R.string.common_confirm))
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { viewModel.toggleResetConfirmation(false) }) {
                            Text(stringResource(R.string.common_cancel))
                        }
                    }
                )
            }

            pendingAutoSelect?.let { mode ->
                val decidedGroups = uiState.clusters.count { uiState.hasDecisions(it) }
                val allDecided = decidedGroups == uiState.clusters.size
                AppAlertDialog(
                    onDismissRequest = { pendingAutoSelect = null },
                    icon = {
                        // Two actions fill the button row, so closing moves to an X, as in the deep analyze dialog.
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(48.dp)
                                    .raisedBackground(MaterialTheme.colorScheme.secondaryContainer, MaterialShapes.Cookie9Sided.toShape()),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            // Offset tucks the glyph into the corner, the dialog's padding away from both edges.
                            IconButton(
                                onClick = { pendingAutoSelect = null },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 12.dp, y = (-12).dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.common_close)
                                )
                            }
                        }
                    },
                    title = {
                        Text(
                            text = stringResource(R.string.duplicates_autoselect_title),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    },
                    text = {
                        Text(
                            if (allDecided) {
                                stringResource(R.string.duplicates_autoselect_all_msg)
                            } else {
                                pluralStringResource(R.plurals.duplicates_autoselect_msg, decidedGroups, decidedGroups)
                            }
                        )
                    },
                    confirmButton = {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(
                                onClick = {
                                    pendingAutoSelect = null
                                    viewModel.applyAutoSelect(mode, onlyUndecidedGroups = false)
                                },
                                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                            ) {
                                Text(stringResource(R.string.duplicates_autoselect_replace_all))
                            }
                            if (!allDecided) {
                                TextButton(
                                    onClick = {
                                        pendingAutoSelect = null
                                        viewModel.applyAutoSelect(mode, onlyUndecidedGroups = true)
                                    }
                                ) {
                                    Text(stringResource(R.string.duplicates_autoselect_only_unsorted))
                                }
                            }
                        }
                    }
                )
            }

            deepAnalyzeTarget?.let { cluster ->
                val downloadBytes = cluster.assets
                    .filter { !it.type.equals("VIDEO", ignoreCase = true) }
                    .sumOf { it.exifInfo?.fileSizeInBytes ?: 0L }
                AppAlertDialog(
                    onDismissRequest = { deepAnalyzeTarget = null },
                    icon = {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(48.dp)
                                    .raisedBackground(MaterialTheme.colorScheme.secondaryContainer, MaterialShapes.Cookie6Sided.toShape()),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ImageSearch,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            IconButton(
                                onClick = { deepAnalyzeTarget = null },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 12.dp, y = (-12).dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.common_close)
                                )
                            }
                        }
                    },
                    title = {
                        Text(
                            text = stringResource(R.string.duplicates_deep_analyze_title),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    },
                    text = { Text(stringResource(R.string.duplicates_deep_analyze_msg, formatSizeStr(downloadBytes))) },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                deepAnalyzeTarget = null
                                viewModel.deepAnalyzeCluster(cluster)
                            }
                        ) {
                            Text(stringResource(R.string.duplicates_deep_analyze_action))
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = {
                                deepAnalyzeTarget = null
                                viewModel.skipDeepAnalyzeConfirmation()
                                viewModel.deepAnalyzeCluster(cluster)
                            }
                        ) {
                            Text(stringResource(R.string.duplicates_deep_analyze_dont_ask))
                        }
                    }
                )
            }

            if (uiState.showDeleteConfirmation) {
                AppAlertDialog(
                    onDismissRequest = { viewModel.toggleDeleteConfirmation(false) },
                    icon = {
                        // Same gem shape and error color as the destructive settings dialogs.
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .raisedBackground(errorFill(), MaterialShapes.Gem.toShape()),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteForever,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onError
                            )
                        }
                    },
                    title = {
                        Text(
                            text = stringResource(R.string.duplicates_delete_confirm_title),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    },
                    text = {
                        Text(
                            pluralStringResource(
                                R.plurals.duplicates_delete_confirm_msg,
                                deleteCount,
                                deleteCount,
                                formatSizeStr(deleteBytes)
                            )
                        )
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                viewModel.toggleDeleteConfirmation(false)
                                viewModel.syncDeletions()
                            },
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                        ) {
                            Text(stringResource(R.string.swipe_delete))
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { viewModel.toggleDeleteConfirmation(false) }) {
                            Text(stringResource(R.string.common_cancel))
                        }
                    }
                )
            }

            if (uiState.isSyncing) {
                Dialog(onDismissRequest = {}) {
                    Surface(
                        modifier = Modifier.dialogPane(MaterialTheme.shapes.extraLarge),
                        shape = MaterialTheme.shapes.extraLarge,
                        color = paneContainerColor(MaterialTheme.colorScheme.surfaceContainerHigh)
                    ) {
                        Row(
                            modifier = Modifier.padding(24.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            LoadingIndicator()
                            Text(
                                text = stringResource(R.string.swipe_syncing),
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }
            }

            if (uiState.isAnalyzingAi) {
                Dialog(onDismissRequest = { viewModel.cancelBestShotAnalysis() }) {
                    Surface(
                        modifier = Modifier.dialogPane(MaterialTheme.shapes.extraLarge),
                        shape = MaterialTheme.shapes.extraLarge,
                        color = paneContainerColor(MaterialTheme.colorScheme.surfaceContainerHigh)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            LoadingIndicator()
                            Text(
                                text = stringResource(R.string.duplicates_ai_analyzing),
                                style = MaterialTheme.typography.titleMedium
                            )
                            val progressState = uiState.aiProgress
                            if (progressState != null) {
                                Text(
                                    text = stringResource(
                                        R.string.duplicates_ai_cluster_progress,
                                        progressState.first,
                                        progressState.second
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(
                                onClick = { viewModel.cancelBestShotAnalysis() }
                            ) {
                                Text(stringResource(R.string.common_cancel))
                            }
                        }
                    }
                }
            }
        }
    }
}
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DuplicatesHeader(
    keepCount: Int,
    deleteCount: Int,
    remainingCount: Int,
    progress: Float,
    onSummaryClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = MaterialTheme.motionScheme.slowSpatialSpec(),
        label = "DuplicatesProgressBarAnimation"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .height(44.dp)
            .raised(RoundedCornerShape(22.dp))
            .clip(RoundedCornerShape(22.dp))
            .background(reliefContainerColor(CardDefaults.cardColors().containerColor))
            .clickable { onSummaryClick() }
            .padding(start = 12.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CircularProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier.size(22.dp).pressed(CircleShape, ReliefDepth.LOW),
                strokeWidth = 3.dp,
                trackColor = reliefContainerColor(MaterialTheme.colorScheme.outlineVariant),
                gapSize = 0.dp
            )
            RemainingInfo(
                remainingText = pluralStringResource(R.plurals.swipe_remaining_left, remainingCount, remainingCount),
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        // Delete first, keep second: the same order as the swipe screen.
        CountBadge(count = deleteCount, description = "$deleteCount ${stringResource(R.string.swipe_delete)}", icon = Icons.Default.Delete, color = MaterialRed)
        Spacer(Modifier.width(10.dp))
        CountBadge(count = keepCount, description = "$keepCount ${stringResource(R.string.swipe_keep)}", icon = Icons.Default.CheckCircle, color = MaterialGreen)
        Spacer(Modifier.width(12.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.List,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun DuplicatesBottomBar(
    uiState: DuplicatesUiState,
    undecidedOnly: Boolean,
    canFilterUndecided: Boolean,
    onToggleUndecidedOnly: () -> Unit,
    onAutoSelect: (AutoSelectMode) -> Unit,
    onSortOrderSelected: (DuplicatesSortOrder) -> Unit,
    modifier: Modifier = Modifier
) {
    // One pill of tiles like the swipe toolbar; labels sit under the icons when the app setting is on and they fit.
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .navigationBarsPadding()
            .padding(start = 24.dp, top = 12.dp, end = 24.dp, bottom = 16.dp)
    ) {
        val iconSize = 24.dp
        val sortLabel = stringResource(R.string.duplicates_sort_button)
        val filterLabel = stringResource(R.string.duplicates_label_undecided)
        // Every label the Select tile can show, so labels don't appear or vanish when its mode changes.
        val labels = listOf(
            sortLabel,
            filterLabel,
            stringResource(R.string.duplicates_select_button),
            stringResource(R.string.duplicates_select_largest),
            stringResource(R.string.duplicates_select_smallest),
            stringResource(R.string.duplicates_select_best_shot_auto),
            stringResource(R.string.duplicates_select_best_shot_single),
            stringResource(R.string.duplicates_select_best_shot_top_2),
            stringResource(R.string.duplicates_select_best_shot_top_3)
        )
        val labelStyle = MaterialTheme.typography.labelSmall
        val textMeasurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val widestLabel = remember(labels, labelStyle, density) {
            with(density) { labels.maxOf { textMeasurer.measure(it, labelStyle).size.width }.toDp() }
        }
        val tileWidth = (maxWidth - 3.dp * 2) / 3
        val showLabels = uiState.showToolbarLabels && widestLabel + 16.dp <= tileWidth

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .actionBarBackground(),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            var sortMenuExpanded by remember { mutableStateOf(false) }

            val sortIcon = when (uiState.sortOrder) {
                DuplicatesSortOrder.CLUSTER_SIZE -> Icons.AutoMirrored.Filled.Sort
                DuplicatesSortOrder.PHOTOS_FIRST -> Icons.Default.Image
                DuplicatesSortOrder.VIDEOS_FIRST -> Icons.Default.Videocam
            }

            Box(modifier = Modifier.weight(checkedWidthFactor(sortMenuExpanded))) {
                ActionTile(
                    onClick = { sortMenuExpanded = true },
                    label = sortLabel,
                    showLabel = showLabels,
                    shape = connectedTileShape(0, 3, outer = 28.dp),
                    checked = sortMenuExpanded,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = sortIcon,
                        contentDescription = sortLabel,
                        modifier = Modifier.size(iconSize)
                    )
                }

                AppDropdownMenu(
                    expanded = sortMenuExpanded,
                    onDismissRequest = { sortMenuExpanded = false },
                    // With the menu's own 8dp, the groups sit 16dp from every edge.
                    modifier = Modifier.padding(vertical = 8.dp),
                    shape = MaterialTheme.shapes.extraLarge,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp, // The menu's alpha fade clips a shadow to its rectangular bounds, flashing grey corners.
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    SortOptionGroup {
                    SortPopupItem(
                        R.string.duplicates_sort_cluster_size,
                        Icons.AutoMirrored.Filled.Sort,
                        uiState.sortOrder == DuplicatesSortOrder.CLUSTER_SIZE
                    ) {
                        sortMenuExpanded = false
                        onSortOrderSelected(DuplicatesSortOrder.CLUSTER_SIZE)
                    }
                    SortPopupItem(
                        R.string.duplicates_sort_photos_first,
                        Icons.Default.Image,
                        uiState.sortOrder == DuplicatesSortOrder.PHOTOS_FIRST
                    ) {
                        sortMenuExpanded = false
                        onSortOrderSelected(DuplicatesSortOrder.PHOTOS_FIRST)
                    }
                    SortPopupItem(
                        R.string.duplicates_sort_videos_first,
                        Icons.Default.Videocam,
                        uiState.sortOrder == DuplicatesSortOrder.VIDEOS_FIRST
                    ) {
                        sortMenuExpanded = false
                        onSortOrderSelected(DuplicatesSortOrder.VIDEOS_FIRST)
                    }
                    }
                }
            }

            Box(modifier = Modifier.weight(1f)) {
                ActionTile(
                    onClick = onToggleUndecidedOnly,
                    label = filterLabel,
                    showLabel = showLabels,
                    enabled = undecidedOnly || canFilterUndecided,
                    shape = connectedTileShape(1, 3, outer = 28.dp),
                    checked = undecidedOnly,
                    highlightWhenChecked = false,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // Like the favorite heart: the outline fills in and is tinted instead of the tile inverting.
                    CompositionLocalProvider(
                        LocalContentColor provides if (undecidedOnly) MaterialTheme.colorScheme.primary else LocalContentColor.current
                    ) {
                        Icon(
                            imageVector = if (undecidedOnly) Icons.Default.FilterAlt else Icons.Outlined.FilterAlt,
                            contentDescription = stringResource(R.string.duplicates_undecided_only),
                            modifier = Modifier.size(iconSize)
                        )
                    }
                }
            }

            var selectMenuExpanded by remember { mutableStateOf(false) }

            val selectButtonText = when (uiState.selectedAutoSelectMode) {
                AutoSelectMode.KEEP_LARGEST -> stringResource(R.string.duplicates_select_largest)
                AutoSelectMode.KEEP_SMALLEST -> stringResource(R.string.duplicates_select_smallest)
                AutoSelectMode.KEEP_BEST_SHOT_AUTO -> stringResource(R.string.duplicates_select_best_shot_auto)
                AutoSelectMode.KEEP_BEST_SHOT_SINGLE -> stringResource(R.string.duplicates_select_best_shot_single)
                AutoSelectMode.KEEP_BEST_SHOT_TOP_2 -> stringResource(R.string.duplicates_select_best_shot_top_2)
                AutoSelectMode.KEEP_BEST_SHOT_TOP_3 -> stringResource(R.string.duplicates_select_best_shot_top_3)
                null -> stringResource(R.string.duplicates_select_button)
            }

            // Same icons as the matching menu items.
            val selectButtonIcon = when (uiState.selectedAutoSelectMode) {
                AutoSelectMode.KEEP_LARGEST -> Icons.Default.ExpandMore
                AutoSelectMode.KEEP_SMALLEST -> Icons.Default.ExpandLess
                else -> Icons.Default.AutoAwesome
            }

            Box(modifier = Modifier.weight(checkedWidthFactor(selectMenuExpanded))) {
                ActionTile(
                    onClick = { selectMenuExpanded = true },
                    label = selectButtonText,
                    showLabel = showLabels,
                    shape = connectedTileShape(2, 3, outer = 28.dp),
                    checked = selectMenuExpanded,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = selectButtonIcon,
                        contentDescription = selectButtonText,
                        modifier = Modifier.size(iconSize)
                    )
                }

                AppDropdownMenu(
                    expanded = selectMenuExpanded,
                    onDismissRequest = { selectMenuExpanded = false },
                    modifier = Modifier.padding(vertical = 8.dp),
                    shape = MaterialTheme.shapes.extraLarge,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp, // The menu's alpha fade clips a shadow to its rectangular bounds, flashing grey corners.
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    // Size-based and best-shot modes as separate groups, as in the swipe sort menu.
                    SortOptionGroup {
                    SortPopupItem(
                        R.string.duplicates_keep_largest,
                        Icons.Default.ExpandMore,
                        uiState.selectedAutoSelectMode == AutoSelectMode.KEEP_LARGEST
                    ) {
                        selectMenuExpanded = false
                        onAutoSelect(AutoSelectMode.KEEP_LARGEST)
                    }
                    SortPopupItem(
                        R.string.duplicates_keep_smallest,
                        Icons.Default.ExpandLess,
                        uiState.selectedAutoSelectMode == AutoSelectMode.KEEP_SMALLEST
                    ) {
                        selectMenuExpanded = false
                        onAutoSelect(AutoSelectMode.KEEP_SMALLEST)
                    }
                    }
                    Spacer(Modifier.height(8.dp))
                    SortOptionGroup {
                    SortPopupItem(
                        R.string.duplicates_best_shot_auto,
                        Icons.Default.AutoAwesome,
                        uiState.selectedAutoSelectMode == AutoSelectMode.KEEP_BEST_SHOT_AUTO
                    ) {
                        selectMenuExpanded = false
                        onAutoSelect(AutoSelectMode.KEEP_BEST_SHOT_AUTO)
                    }
                    SortPopupItem(
                        R.string.duplicates_best_shot_single,
                        Icons.Default.AutoAwesome,
                        uiState.selectedAutoSelectMode == AutoSelectMode.KEEP_BEST_SHOT_SINGLE
                    ) {
                        selectMenuExpanded = false
                        onAutoSelect(AutoSelectMode.KEEP_BEST_SHOT_SINGLE)
                    }
                    SortPopupItem(
                        R.string.duplicates_best_shot_top_2,
                        Icons.Default.AutoAwesome,
                        uiState.selectedAutoSelectMode == AutoSelectMode.KEEP_BEST_SHOT_TOP_2
                    ) {
                        selectMenuExpanded = false
                        onAutoSelect(AutoSelectMode.KEEP_BEST_SHOT_TOP_2)
                    }
                    SortPopupItem(
                        R.string.duplicates_best_shot_top_3,
                        Icons.Default.AutoAwesome,
                        uiState.selectedAutoSelectMode == AutoSelectMode.KEEP_BEST_SHOT_TOP_3
                    ) {
                        selectMenuExpanded = false
                        onAutoSelect(AutoSelectMode.KEEP_BEST_SHOT_TOP_3)
                    }
                    }
                }
            }
        }
    }
}

/**
 * Pinch-to-peek for the duplicates grid. It runs on the whole screen instead of on each thumbnail, so every
 * finger counts: a pinch that starts on a thumbnail keeps zooming when fingers are lifted and put back down
 * anywhere, until all fingers are up. It listens in the Initial pass and consumes everything once active, so
 * the list and rows don't scroll and thumbnail taps don't fire mid-pinch.
 */
private fun Modifier.pinchToPeek(
    thumbnails: Map<String, Pair<Asset, Rect>>,
    windowOffset: () -> Offset,
    canStartAt: (Offset) -> Boolean,
    decisionOf: (Asset) -> DuplicateDecision,
    onZoom: (ZoomData) -> Unit,
): Modifier = pointerInput(Unit) {
    fun thumbnailAt(windowPoint: Offset): Asset? =
        if (!canStartAt(windowPoint)) null
        else thumbnails.values.firstOrNull { (_, bounds) -> bounds.contains(windowPoint) }?.first

    awaitEachGesture {
        val firstDown = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var target: Asset? = null
        var lastBounds = Rect.Zero
        var scale = 1f
        var offset = Offset.Zero

        do {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val pressed = event.changes.filter { it.pressed }

            if (target == null && pressed.size >= 2) {
                val centroid = pressed.fold(Offset.Zero) { acc, change -> acc + change.position } / pressed.size.toFloat()
                target = thumbnailAt(centroid + windowOffset()) ?: thumbnailAt(firstDown.position + windowOffset())
            }

            val asset = target
            if (asset != null) {
                if (pressed.size >= 2) {
                    scale = (scale * event.calculateZoom()).coerceIn(1f, 4f)
                }
                val pan = event.calculatePan()
                val maxOffset = 250f * scale
                offset = Offset(
                    (offset.x + pan.x).coerceIn(-maxOffset, maxOffset),
                    (offset.y + pan.y).coerceIn(-maxOffset, maxOffset)
                )
                lastBounds = thumbnails[asset.id]?.second ?: lastBounds
                onZoom(ZoomData(asset, decisionOf(asset), lastBounds, scale, offset, isGestureActive = true))
                event.changes.forEach { it.consume() }
            }
        } while (event.changes.any { it.pressed })

        target?.let { asset ->
            lastBounds = thumbnails[asset.id]?.second ?: lastBounds
            onZoom(ZoomData(asset, decisionOf(asset), lastBounds, scale, offset, isGestureActive = false))
        }
    }
}

