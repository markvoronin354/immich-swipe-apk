package com.markvoronin.immichswipe.feature.home.components

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.util.lerp
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.TransformResult
import androidx.graphics.shapes.rectangle
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Size as CoilSize
import com.markvoronin.immichswipe.feature.settings.components.FadingEdges
import com.markvoronin.immichswipe.feature.settings.components.fadingEdges
import com.markvoronin.immichswipe.feature.settings.components.verticalFadingEdges
import kotlinx.coroutines.flow.collectLatest

internal val GridCoverCorner = 16.dp
internal val ListCoverCorner = 12.dp

// A spring stops once it is within 0.01 of its target. Covers can fly far, where 1% is a visible jump, so the arrival is
// animated on a larger scale. Much larger, and it would go on long after the covers look still.
private const val ArrivalScale = 20f

// The layers of one cover, from its order up to the next cover's.
private const val IconLayer = 0.25f
private const val LabelLayer = 0.5f
private const val BadgeLayer = 0.75f

/** One of the two album layouts while it is on screen, possibly on its way in or out. */
@Stable
class AlbumLayoutScope internal constructor(
    internal val sharedScope: SharedTransitionScope,
    internal val visibilityScope: AnimatedVisibilityScope,
    internal val listState: LazyListState,
    internal val gridState: LazyGridState,
    private val isGrid: Boolean,
    private val gridArrival: () -> Float,
    private val switching: () -> Boolean,
    private val settling: () -> Float,
) {
    /** 1 once this layout is in place, 0 while the other one is. */
    internal val arrival: Float
        get() = if (isGrid) gridArrival() else 1f - gridArrival()

    /**
     * The alpha of what belongs to a cover but doesn't fly with it: 0 while covers fly, and up to 1 once they lie still.
     * Covers overshoot a little, so any earlier the two would visibly come apart.
     */
    internal val settledAlpha: Float
        get() = if (isSwitching) 0f else settling()

    /** False for the layout that is on its way out. */
    internal val isCurrent: Boolean
        get() = visibilityScope.transition.targetState == EnterExitState.Visible

    /** True while covers fly. */
    internal val isSwitching: Boolean
        get() = switching()
}

internal val LocalAlbumLayoutScope = compositionLocalOf<AlbumLayoutScope?> { null }

/**
 * Switches between the album grid (true) and list (false). Album covers fly between their two positions with all that
 * is drawn on them, the rest crossfades. The covers have their own shared transition, clipped to this area so they
 * can't cross the bars above.
 *
 * Flying covers are drawn over both layouts, out of reach of the fade on the layouts' own edges. So during a switch
 * the edges of this whole area fade, and those of the layouts (see [isAlbumLayoutSwitching]) don't.
 */
@Composable
fun AlbumLayoutSwitcher(
    layoutTransition: Transition<Boolean>,
    listState: LazyListState,
    gridState: LazyGridState,
    modifier: Modifier = Modifier,
    content: @Composable (isGrid: Boolean) -> Unit,
) {
    val fadeSpec = MaterialTheme.motionScheme.slowEffectsSpec<Float>()
    val arrivalSpec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    val scaledArrival = layoutTransition.animateFloat(
        transitionSpec = { arrivalSpec },
        label = "gridArrival"
    ) { if (it) ArrivalScale else 0f }
    val gridArrival = remember(scaledArrival) { { scaledArrival.value / ArrivalScale } }
    SharedTransitionScope { sharedModifier ->
        val sharedScope = this
        val switching = remember(layoutTransition, sharedScope) {
            {
                layoutTransition.isRunning || layoutTransition.currentState != layoutTransition.targetState ||
                    sharedScope.isTransitionActive
            }
        }
        val settling = remember { Animatable(1f) }
                LaunchedEffect(switching, fadeSpec) {
            snapshotFlow(switching).collectLatest { if (it) settling.snapTo(0f) else settling.animateTo(1f, fadeSpec) }
        }
        layoutTransition.AnimatedContent(
            modifier = modifier
                .clipToBounds()
                .verticalFadingEdges(AlbumFadeLength, enabled = switching) { lengthPx ->
                    val list = listState.fadingEdges(lengthPx)
                    val grid = gridState.fadingEdges(lengthPx)
                    val fraction = gridArrival().coerceIn(0f, 1f)
                    FadingEdges(
                        top = lerp(list.top, grid.top, fraction),
                        bottom = lerp(list.bottom, grid.bottom, fraction)
                    )
                }
                .then(sharedModifier)
                .fillMaxSize(),
            transitionSpec = { ContentTransform(fadeIn(fadeSpec), fadeOut(fadeSpec), sizeTransform = null) },
        ) { isGrid ->
            val visibilityScope = this
            val layoutScope = remember(sharedScope, visibilityScope, listState, gridState, gridArrival, switching) {
                AlbumLayoutScope(sharedScope, visibilityScope, listState, gridState, isGrid, gridArrival, switching) {
                    settling.value
                }
            }
            CompositionLocalProvider(LocalAlbumLayoutScope provides layoutScope) { content(isGrid) }
        }
    }
}

/** For the layouts' own edge fade, which [AlbumLayoutSwitcher] takes over while this returns true. */
@Composable
internal fun isAlbumLayoutSwitching(): () -> Boolean {
    val layout = LocalAlbumLayoutScope.current
    return remember(layout) { { layout?.isSwitching == true } }
}

/**
 * For a grid tile whose album the list doesn't show, so that its cover has nothing to fly to or from. The whole tile
 * then flies to where the list would have it, past the edge of the screen. Other tiles are left alone.
 */
@Composable
fun Modifier.flyBeyondList(itemKey: String, order: Int): Modifier {
    val layout = LocalAlbumLayoutScope.current ?: return this
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val isFlying = remember(layout, itemKey) {
        {
            val rows = layout.listState.layoutInfo.visibleItemsInfo
            layout.isSwitching && rows.isNotEmpty() && rows.none { it.key == itemKey }
        }
    }
    return with(layout.sharedScope) {
        this@flyBeyondList
            .renderInSharedTransitionScopeOverlay(zIndexInOverlay = order.toFloat(), renderInOverlay = isFlying)
            .graphicsLayer {
                if (!isFlying()) return@graphicsLayer
                val tile = layout.gridState.layoutInfo.visibleItemsInfo.find { it.key == itemKey } ?: return@graphicsLayer
                val rows = layout.listState.layoutInfo.visibleItemsInfo
                val rowHeight = (rows.findLast { it.contentType == AlbumContentType } ?: rows.last()).size
                val rowTop = estimateRowTop(
                    itemIndex = tile.index,
                    firstIndex = rows.first().index,
                    firstTop = rows.first().offset,
                    lastIndex = rows.last().index,
                    lastBottom = rows.last().offset + rows.last().size,
                    rowHeight = rowHeight
                )
                val thumbnailSize = AlbumListThumbnailSize.toPx()
                // Both layouts have the same padding at the top, so their offsets compare. The tile is at the bottom
                // of its grid item, below the gap to the row above.
                val fromY = rowTop + (rowHeight - thumbnailSize) / 2
                val toY = tile.offset.y + tile.size.height - size.height
                val fromX = AlbumListThumbnailInset.toPx()
                val toX = AlbumGridSidePadding.toPx() + tile.column * (size.width + AlbumGridSpacing.toPx())

                val away = 1f - layout.arrival
                val scale = lerp(1f, thumbnailSize / size.width, away)
                transformOrigin = TransformOrigin(if (isRtl) 1f else 0f, 0f)
                scaleX = scale
                scaleY = scale
                translationX = (fromX - toX) * away * if (isRtl) -1 else 1
                translationY = (fromY - toY) * away
            }
    }
}

/**
 * Flies an album's photo between the grid and the list, rounding its corners from [otherCorner] in the layout it
 * leaves to [corner] in this one. An album that isn't [isOnScreen] in the layout it leaves has no cover to fly from; see
 * [flyBeyondList].
 *
 * A cover is made of several layers that fly in step: this photo or a [sharedAlbumTile] with a [sharedAlbumIcon], and
 * the [sharedAlbumLabel] on top. [order] (see [albumCoverOrder]) keeps them together when covers cross each other.
 */
@Composable
fun Modifier.sharedAlbumCover(
    albumId: String,
    order: Int,
    corner: Dp,
    otherCorner: Dp,
    isOnScreen: () -> Boolean,
): Modifier {
    val layout = LocalAlbumLayoutScope.current ?: return this
    return with(layout.sharedScope) {
        this@sharedAlbumCover.sharedElement(
            sharedContentState = rememberSharedContentState("album-cover-$albumId", rememberCoverConfig(layout, isOnScreen)),
            animatedVisibilityScope = layout.visibilityScope,
            boundsTransform = rememberCoverBoundsTransform(),
            zIndexInOverlay = order.toFloat(),
            clipInOverlayDuringTransition = NoClip,
        )
    }.graphicsLayer {
        shape = RoundedCornerShape(lerp(otherCorner, corner, layout.arrival))
        clip = true
    }
}

/**
 * Like [sharedAlbumCover], for the colored background of an album without a photo. In the list that background has
 * the outline of [listPolygon], so it morphs between that and the grid's rounded tile. Without a polygon the list's
 * tile is rounded like a photo.
 */
@Composable
fun Modifier.sharedAlbumTile(
    albumId: String,
    order: Int,
    listPolygon: RoundedPolygon?,
    isInGrid: Boolean,
    isOnScreen: () -> Boolean,
): Modifier {
    val layout = LocalAlbumLayoutScope.current ?: return this
    val gridTileWidth = albumGridTileWidth(LocalWindowInfo.current.containerDpSize.width)
    val morph = remember(listPolygon, gridTileWidth) { listPolygon?.let { gridToListMorph(gridTileWidth, it) } }
    return with(layout.sharedScope) {
        this@sharedAlbumTile.sharedElement(
            sharedContentState = rememberSharedContentState("album-tile-$albumId", rememberCoverConfig(layout, isOnScreen)),
            animatedVisibilityScope = layout.visibilityScope,
            boundsTransform = rememberCoverBoundsTransform(),
            zIndexInOverlay = order.toFloat(),
            clipInOverlayDuringTransition = NoClip,
        )
    }.graphicsLayer {
        val listFraction = if (isInGrid) 1f - layout.arrival else layout.arrival
        shape = if (morph == null) {
            RoundedCornerShape(lerp(GridCoverCorner, ListCoverCorner, listFraction))
        } else {
            MorphShape(morph, listFraction.coerceIn(0f, 1f))
        }
        clip = true
    }
}

/** The icon on a [sharedAlbumTile]. */
@Composable
fun Modifier.sharedAlbumIcon(albumId: String, order: Int, isOnScreen: () -> Boolean): Modifier {
    val layout = LocalAlbumLayoutScope.current ?: return this
    val contentState = with(layout.sharedScope) {
        rememberSharedContentState("album-icon-$albumId", rememberCoverConfig(layout, isOnScreen))
    }
    return sharedCoverLayer(
        contentState = contentState,
        layout = layout,
        zIndex = order + IconLayer,
        contentScale = ContentScale.Fit,
    )
}

/**
 * What the grid writes on a cover: the name and the badges. The list has no such label, so it
 * puts an empty one of the same size as its cover there. That gives the grid's label somewhere to fade out to.
 */
@Composable
fun Modifier.sharedAlbumLabel(
    albumId: String,
    order: Int,
    isInGrid: Boolean,
    isOnScreen: () -> Boolean,
): Modifier {
    val layout = LocalAlbumLayoutScope.current ?: return this
    val contentState = with(layout.sharedScope) {
        rememberSharedContentState("album-label-$albumId", rememberCoverConfig(layout, isOnScreen))
    }
    return sharedCoverLayer(
        contentState = contentState,
        layout = layout,
        zIndex = order + LabelLayer,
        // The list's covers are square and the grid's are taller: keep the text at the bottom and cut off the top.
        contentScale = ContentScale.FillWidth,
        alignment = Alignment.BottomCenter,
    ).graphicsLayer {
        if (!isInGrid) return@graphicsLayer
        if (!contentState.isMatchFound) {
            // The tile flies as a whole (see flyBeyondList), so only the fade is missing.
            alpha = layout.arrival.coerceIn(0f, 1f)
            return@graphicsLayer
        }
        // The label keeps its own size and is scaled to the width of the flying cover, so its clip is scaled back up.
        val coverWidth = lerp(AlbumListThumbnailSize.toPx(), size.width, layout.arrival)
        val coverHeight = lerp(AlbumListThumbnailSize.toPx(), size.height, layout.arrival)
        val scale = coverWidth / size.width
        shape = BottomRoundRectShape(
            height = coverHeight / scale,
            radius = lerp(ListCoverCorner, GridCoverCorner, layout.arrival).toPx() / scale
        )
        clip = true
    }
}

@Composable
private fun Modifier.sharedCoverLayer(
    contentState: SharedTransitionScope.SharedContentState,
    layout: AlbumLayoutScope,
    zIndex: Float,
    contentScale: ContentScale,
    alignment: Alignment = Alignment.Center,
): Modifier {
    val fadeSpec = MaterialTheme.motionScheme.slowEffectsSpec<Float>()
    return with(layout.sharedScope) {
        this@sharedCoverLayer.sharedBounds(
            sharedContentState = contentState,
            animatedVisibilityScope = layout.visibilityScope,
            enter = fadeIn(fadeSpec),
            exit = fadeOut(fadeSpec),
            boundsTransform = rememberCoverBoundsTransform(),
            resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(contentScale, alignment),
            zIndexInOverlay = zIndex,
            clipInOverlayDuringTransition = NoClip,
        )
    }
}

/** Keeps a control that floats over the albums above the flying covers, fading it with its layout. */
@Composable
fun Modifier.aboveSharedCovers(): Modifier {
    val layout = LocalAlbumLayoutScope.current ?: return this
    val fadeSpec = MaterialTheme.motionScheme.slowEffectsSpec<Float>()
    return with(layout.sharedScope) {
        with(layout.visibilityScope) {
            this@aboveSharedCovers
                .renderInSharedTransitionScopeOverlay(zIndexInOverlay = Float.MAX_VALUE)
                .animateEnterExit(enter = fadeIn(fadeSpec), exit = fadeOut(fadeSpec))
        }
    }
}

/** For a badge on the edge of a list cover: above that cover, but only shown once it has landed. */
@Composable
fun Modifier.sharedCoverBadge(order: Int): Modifier {
    val layout = LocalAlbumLayoutScope.current ?: return this
    return with(layout.sharedScope) {
        this@sharedCoverBadge
            .renderInSharedTransitionScopeOverlay(zIndexInOverlay = order + BadgeLayer)
            .graphicsLayer { alpha = layout.settledAlpha }
    }
}

/**
 * Darkens the bottom of a cover for the grid's text on it, and fades in and out with the grid. It is part of the cover
 * and not of the [sharedAlbumLabel], as the two can be a pixel apart in flight, which flashes along the cover's edge.
 */
@Composable
internal fun Modifier.coverScrim(isInGrid: Boolean): Modifier {
    val layout = LocalAlbumLayoutScope.current
    return drawWithCache {
        // Covers only the text area so the photo stays bright; tall enough for a two-line name.
        val top = size.height * 0.4f
        val scrim = Brush.verticalGradient(
            0f to Color.Transparent,
            0.3f to Color.Black.copy(alpha = 0.5f),
            1f to Color.Black.copy(alpha = 0.85f),
            startY = top,
            endY = size.height
        )
        onDrawWithContent {
            drawContent()
            val arrival = layout?.arrival ?: 1f
            val alpha = (if (isInGrid) arrival else 1f - arrival).coerceIn(0f, 1f)
            if (alpha > 0f) drawRect(scrim, Offset(0f, top), Size(size.width, size.height - top), alpha)
        }
    }
}

/** The alpha of a surface under a cover. It stays in place while the cover flies, so it only shows once that has landed. */
@Composable
internal fun coverSurfaceAlpha(): () -> Float {
    val layout = LocalAlbumLayoutScope.current
    return remember(layout) { { layout?.settledAlpha ?: 1f } }
}

/**
 * The cover request shared by both layouts. Loading the thumbnail at its own size, whatever the size on screen, gives
 * both the same entry in the memory cache, so a cover doesn't reload when the layout switches.
 */
internal fun albumCoverRequest(context: Context, baseUrl: String, assetId: String): ImageRequest =
    ImageRequest.Builder(context)
        .data("$baseUrl/api/assets/$assetId/thumbnail?format=WEBP&size=thumbnail")
        .size(CoilSize.ORIGINAL)
        .crossfade(true)
        .memoryCachePolicy(CachePolicy.ENABLED)
        .diskCachePolicy(CachePolicy.ENABLED)
        .build()

/**
 * Lazy layouts keep some items composed that they no longer show, and those remember where they last were. Without
 * the check, their covers would fly in from there.
 */
@Composable
private fun rememberCoverConfig(
    layout: AlbumLayoutScope,
    isOnScreen: () -> Boolean,
): SharedTransitionScope.SharedContentConfig {
    val currentIsOnScreen by rememberUpdatedState(isOnScreen)
    return remember(layout) {
        object : SharedTransitionScope.SharedContentConfig {
            // The layout coming in hasn't been measured yet, so only the one going out can be asked.
            override val SharedTransitionScope.SharedContentState.isEnabled: Boolean
                get() = layout.isCurrent || currentIsOnScreen()
        }
    }
}

@Composable
private fun rememberCoverBoundsTransform(): BoundsTransform {
    val spec = MaterialTheme.motionScheme.slowSpatialSpec<Rect>()
    return remember(spec) {
        // By default the spring would go on to a hundredth of a pixel, and what waits for the covers to lie still with it.
        val visibleSpec = if (spec is SpringSpec) spring(spec.dampingRatio, spec.stiffness, Rect.VisibilityThreshold) else spec
        BoundsTransform { _, _ -> visibleSpec }
    }
}

/**
 * The library keeps an overlay clip apart from what it clips and can draw the two a frame apart, which cuts off the
 * edges of a fast cover. So all covers bring their own clip, inside the shared element.
 */
private object NoClip : SharedTransitionScope.OverlayClip {
    override fun getClipPath(
        sharedContentState: SharedTransitionScope.SharedContentState,
        bounds: Rect,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Path? = null
}

/** A rounded rectangle at the bottom, with the full width but only [height] high. */
private class BottomRoundRectShape(private val height: Float, private val radius: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(RoundRect(0f, size.height - height, size.width, size.height, CornerRadius(radius)))
}

/** The outline of [morph] at [progress], stretched to the size it's drawn at. */
private class MorphShape(private val morph: Morph, private val progress: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = Path()
        morph.asCubics(progress).forEachIndexed { index, cubic ->
            if (index == 0) path.moveTo(cubic.anchor0X * size.width, cubic.anchor0Y * size.height)
            path.cubicTo(
                cubic.control0X * size.width, cubic.control0Y * size.height,
                cubic.control1X * size.width, cubic.control1Y * size.height,
                cubic.anchor1X * size.width, cubic.anchor1Y * size.height
            )
        }
        path.close()
        return Outline.Generic(path)
    }
}

/** From the grid's rounded tile (progress 0) to [listPolygon] (progress 1), both filling the same unit square. */
private fun gridToListMorph(gridTileWidth: Dp, listPolygon: RoundedPolygon): Morph {
    val gridTile = RoundedPolygon.rectangle(
        width = AlbumGridTileAspectRatio,
        height = 1f,
        rounding = CornerRounding(GridCoverCorner / (gridTileWidth / AlbumGridTileAspectRatio)),
        centerX = AlbumGridTileAspectRatio / 2,
        centerY = 0.5f
    ).transformed { x, y -> TransformResult(x / AlbumGridTileAspectRatio, y) }
    // Centered like toShape() does, so the outline doesn't shift on landing.
    val listBounds = listPolygon.calculateBounds().let { Rect(it[0], it[1], it[2], it[3]) }
    val listTile = listPolygon.transformed { x, y ->
        TransformResult(x + 0.5f - listBounds.center.x, y + 0.5f - listBounds.center.y)
    }
    return Morph(gridTile, listTile)
}
