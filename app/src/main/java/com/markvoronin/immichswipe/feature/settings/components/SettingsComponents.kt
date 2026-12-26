package com.markvoronin.immichswipe.feature.settings.components

import android.graphics.Matrix
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.toPath
import com.markvoronin.immichswipe.R
import com.markvoronin.immichswipe.core.AppPalette
import com.markvoronin.immichswipe.core.PaletteStyle
import com.markvoronin.immichswipe.core.AppTheme
import com.markvoronin.immichswipe.feature.common.ReliefSegment
import com.markvoronin.immichswipe.feature.common.ReliefSlider
import com.markvoronin.immichswipe.feature.common.ReliefSwitch
import com.markvoronin.immichswipe.feature.common.ReliefTrack
import com.markvoronin.immichswipe.feature.swipe.components.connectedTileShape
import com.markvoronin.immichswipe.ui.theme.ReliefDepth
import com.markvoronin.immichswipe.ui.theme.colorScheme
import com.markvoronin.immichswipe.ui.theme.errorFill
import com.markvoronin.immichswipe.ui.theme.hasOwnSurfaces
import com.markvoronin.immichswipe.ui.theme.raised
import com.markvoronin.immichswipe.ui.theme.reliefContainerColor
import com.markvoronin.immichswipe.ui.theme.sectionTitleColor
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

private const val JiggleGrow = 0.07f

/** How far content fades out at the top and bottom of a scrolling area, in pixels. */
internal data class FadingEdges(val top: Float, val bottom: Float)

private fun ScrollState.fadingEdges(lengthPx: Float): FadingEdges {
    val remainingScroll = (maxValue - value).toFloat().coerceAtLeast(0f)
    return FadingEdges(
        top = minOf(value.toFloat(), lengthPx),
        bottom = if (maxValue == Int.MAX_VALUE) lengthPx else minOf(remainingScroll, lengthPx)
    )
}

internal fun LazyListState.fadingEdges(lengthPx: Float) = FadingEdges(
    top = if (firstVisibleItemIndex == 0) minOf(firstVisibleItemScrollOffset.toFloat(), lengthPx) else lengthPx,
    bottom = if (canScrollForward) lengthPx else 0f
)

internal fun LazyGridState.fadingEdges(lengthPx: Float) = FadingEdges(
    top = if (firstVisibleItemIndex == 0) minOf(firstVisibleItemScrollOffset.toFloat(), lengthPx) else lengthPx,
    bottom = if (canScrollForward) lengthPx else 0f
)

fun Modifier.verticalFadingEdges(
    scrollState: ScrollState,
    length: Dp = 32.dp
): Modifier = verticalFadingEdges(length) { scrollState.fadingEdges(it) }

fun Modifier.verticalFadingEdges(
    lazyListState: LazyListState,
    length: Dp = 32.dp,
    enabled: () -> Boolean = { true }
): Modifier = verticalFadingEdges(length, enabled) { lazyListState.fadingEdges(it) }

fun Modifier.verticalFadingEdges(
    lazyGridState: LazyGridState,
    length: Dp = 32.dp,
    enabled: () -> Boolean = { true }
): Modifier = verticalFadingEdges(length, enabled) { lazyGridState.fadingEdges(it) }

/** [edges] gets [length] in pixels. */
internal fun Modifier.verticalFadingEdges(
    length: Dp,
    enabled: () -> Boolean = { true },
    edges: (lengthPx: Float) -> FadingEdges
): Modifier = this
    .graphicsLayer { compositingStrategy = if (enabled()) CompositingStrategy.Offscreen else CompositingStrategy.Auto }
    .drawWithContent {
        drawContent()

        val lengthPx = length.toPx()
        if (lengthPx <= 0f || !enabled()) return@drawWithContent
        val (topFadePx, bottomFadePx) = edges(lengthPx)

        if (topFadePx > 0f) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Black, Color.Transparent),
                    startY = 0f,
                    endY = topFadePx
                ),
                blendMode = BlendMode.DstOut
            )
        }

        if (bottomFadePx > 0f) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color.Black),
                    startY = size.height - bottomFadePx,
                    endY = size.height
                ),
                blendMode = BlendMode.DstOut
            )
        }
    }

fun Modifier.horizontalFadingEdges(
    lazyListState: LazyListState,
    length: Dp = 24.dp
): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()

        val lengthPx = length.toPx()
        if (lengthPx <= 0f) return@drawWithContent

        val leftFadePx = if (lazyListState.firstVisibleItemIndex == 0) {
            minOf(lazyListState.firstVisibleItemScrollOffset.toFloat(), lengthPx)
        } else {
            lengthPx
        }

        val rightFadePx = if (lazyListState.canScrollForward) {
            lengthPx
        } else {
            0f
        }

        if (leftFadePx > 0f) {
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Black, Color.Transparent),
                    startX = 0f,
                    endX = leftFadePx
                ),
                blendMode = BlendMode.DstOut
            )
        }

        if (rightFadePx > 0f) {
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, Color.Black),
                    startX = size.width - rightFadePx,
                    endX = size.width
                ),
                blendMode = BlendMode.DstOut
            )
        }
    }

@Composable
fun SettingsSection(
    title: String,
    topContent: @Composable () -> Unit = {},
    content: @Composable () -> Unit
) {
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
        ) {
            Spacer(
                Modifier
                    .size(8.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = sectionTitleColor()
            )
        }
        topContent()
        Surface(
            modifier = Modifier.fillMaxWidth().raised(RoundedCornerShape(28.dp)),
            shape = RoundedCornerShape(28.dp),
            color = reliefContainerColor(MaterialTheme.colorScheme.surfaceContainerHigh),
            tonalElevation = 0.dp
        ) {
            content()
        }
    }
}

/** Cuts a group into tiles. A neumorphic or glass group stays a single raised card. */
@Composable
fun SettingsItemGap(color: Color = MaterialTheme.colorScheme.background) {
    if (hasOwnSurfaces()) return
    Spacer(
        Modifier
            .fillMaxWidth()
            .height(3.dp)
            .background(color)
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SettingsItemIcon(
    icon: ImageVector,
    isDestructive: Boolean = false,
    checked: Boolean? = null,
    shapeRotation: Float = 0f,
    size: Dp = 40.dp,
    iconSize: Dp = 22.dp
) {
    val background = when {
        isDestructive -> errorFill()
        checked == null -> MaterialTheme.colorScheme.secondaryContainer
        checked -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val tint = when {
        isDestructive -> MaterialTheme.colorScheme.onError
        checked == null -> MaterialTheme.colorScheme.onSecondaryContainer
        checked -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.outline
    }
    val shape = when {
        isDestructive -> MaterialShapes.Gem.toShape()
        checked == null -> MaterialShapes.Cookie6Sided.toShape()
        else -> animatedCookieShape(checked, MaterialTheme.motionScheme.fastSpatialSpec())
    }
    val isRaised = hasOwnSurfaces()
    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .matchParentSize()
                // A relief keeps its place, for its light to keep coming from the same side.
                .graphicsLayer { rotationZ = if (isRaised) 0f else shapeRotation }
                .then(
                    if (isRaised) {
                        Modifier.raised(shape, ReliefDepth.LOW, face = background.takeUnless { checked == false } ?: Color.Unspecified)
                    } else {
                        Modifier.background(background, shape)
                    }
                )
        )
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(iconSize))
    }
}

@Composable
fun SettingsClickableItem(
    title: String,
    subtitle: String,
    icon: ImageVector,
    isDestructive: Boolean = false,
    onClick: () -> Unit
) {
    val effectiveTitleColor = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsItemIcon(icon, isDestructive)
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = effectiveTitleColor
            )
            if (subtitle.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }
        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
fun SettingsToggleItem(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    icon: ImageVector
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsItemIcon(icon, checked = checked)
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold
            )
            if (subtitle.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }
        SettingsSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
fun SettingsSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier
) {
    if (hasOwnSurfaces()) {
        ReliefSwitch(checked, onCheckedChange, modifier)
        return
    }
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        colors = SwitchDefaults.colors(checkedIconColor = MaterialTheme.colorScheme.primary),
        thumbContent = if (checked) {
            {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    modifier = Modifier.size(SwitchDefaults.IconSize)
                )
            }
        } else null
    )
}

/** A slider from 0 to 1. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (hasOwnSurfaces()) {
        ReliefSlider(value, onValueChange, onValueChangeFinished, modifier)
        return
    }
    val state = remember { SliderState(value) }
    state.value = value
    Slider(state = state, onValueChange = onValueChange, onValueChangeFinished = onValueChangeFinished, modifier = modifier)
}

@Composable
fun SettingsToggleItemSmall(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    icon: ImageVector,
    description: String? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SettingsItemIcon(icon, checked = checked, size = 38.dp, iconSize = 20.dp)
            Spacer(Modifier.width(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            SettingsSwitch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = Modifier.scale(0.8f)
            )
        }
        if (description != null) {
            Text(
                text = description,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
                modifier = Modifier.padding(start = 58.dp, end = 16.dp, bottom = 8.dp)
            )
        }
    }
}

@Stable
class JiggleGroup(private val count: Int, private val grow: Float = JiggleGrow) {
    var tappedIndex by mutableIntStateOf(-1)
        private set
    var tapToken by mutableIntStateOf(0)
        private set

    fun tap(index: Int) {
        tappedIndex = index
        tapToken++
    }

    internal fun clear() {
        tappedIndex = -1
    }

    @Composable
    fun factor(index: Int): Float {
        val target = when {
            tappedIndex < 0 -> 1f
            tappedIndex == index -> 1f + grow
            else -> 1f - grow / (count - 1).coerceAtLeast(1)
        }
        val spec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
        return animateFloatAsState(targetValue = target, animationSpec = spec, label = "jiggleFactor").value
    }
}

@Composable
fun rememberJiggleGroup(count: Int, grow: Float = JiggleGrow): JiggleGroup {
    val group = remember(count, grow) { JiggleGroup(count, grow) }
    LaunchedEffect(group.tapToken) {
        if (group.tappedIndex >= 0) {
            delay(120.milliseconds)
            group.clear()
        }
    }
    return group
}

/** A toggle button that shows its [icon] while selected. Its [text] shrinks if it doesn't fit on a single line. */
@Composable
fun ThemeModeButton(
    text: String,
    icon: ImageVector?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    index: Int = 0,
    count: Int = 1,
) {
    SettingsToggleButton(
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        index = index,
        count = count
    ) {
        AnimatedVisibility(
            visible = selected && icon != null,
            enter = fadeIn(MaterialTheme.motionScheme.slowEffectsSpec()) + expandHorizontally(MaterialTheme.motionScheme.defaultSpatialSpec(), expandFrom = Alignment.Start),
            exit = fadeOut(MaterialTheme.motionScheme.slowEffectsSpec()) + shrinkHorizontally(MaterialTheme.motionScheme.defaultSpatialSpec(), shrinkTowards = Alignment.Start)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
            }
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = MaterialTheme.typography.labelLarge.fontSize)
        )
    }
}

// Half the height of a neumorphic toggle button, for the ends of its track to be round.
private val ToggleTrackCorner = 22.dp

/** A card of a settings sub-screen. */
@Composable
internal fun SettingsCard(content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    Surface(
        modifier = Modifier.fillMaxWidth().raised(shape),
        shape = shape,
        color = reliefContainerColor(MaterialTheme.colorScheme.surfaceContainerHigh),
        tonalElevation = 0.dp,
        content = content
    )
}

/**
 * Around a group of [SettingsToggleButton]s. [content] gets the modifier for the layout holding them, which draws the
 * track they share in the neumorphic style and does nothing in the standard one.
 */
@Composable
internal fun ToggleTrack(content: @Composable (track: Modifier) -> Unit) {
    if (hasOwnSurfaces()) ReliefTrack(ToggleTrackCorner, content) else content(Modifier)
}

/** The space between [SettingsToggleButton]s, which touch when they share a track. */
@Composable
internal fun toggleGap(): Dp = if (hasOwnSurfaces()) 0.dp else 3.dp

/** The row holding a group of toggle buttons. */
@Composable
internal fun SettingsToggleRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    ToggleTrack { track ->
        Row(
            modifier = modifier.fillMaxWidth().then(track),
            horizontalArrangement = Arrangement.spacedBy(toggleGap()),
            content = content
        )
    }
}

/** Centered rows of toggle buttons that set their own width. */
@Composable
internal fun SettingsToggleGrid(content: @Composable ColumnScope.() -> Unit) {
    ToggleTrack { track ->
        Column(
            modifier = Modifier.fillMaxWidth().wrapContentWidth().then(track),
            verticalArrangement = Arrangement.spacedBy(toggleGap()),
            content = content
        )
    }
}

@Composable
internal fun unselectedTileColor(): Color =
    if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) {
        MaterialTheme.colorScheme.surfaceContainerHighest
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
    }

@Composable
fun SettingsToggleButton(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    index: Int = 0,
    count: Int = 1,
    tileShape: RoundedCornerShape? = null,
    checkedTileShape: RoundedCornerShape? = null,
    content: @Composable RowScope.() -> Unit
) {
    if (hasOwnSurfaces()) {
        ReliefSegment(selected, onClick, modifier.height(ToggleTrackCorner * 2), content = content)
        return
    }
    val shape = tileShape ?: connectedTileShape(index, count, outer = 24.dp)
    val checkedShape = checkedTileShape ?: if (tileShape == null) CircleShape else shape
    ToggleButton(
        checked = selected,
        onCheckedChange = { onClick() },
        shapes = ToggleButtonShapes(shape = shape, pressedShape = RoundedCornerShape(10.dp), checkedShape = checkedShape),
        modifier = modifier.height(40.dp),
        colors = ToggleButtonDefaults.colors(
            containerColor = unselectedTileColor(),
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer
        ),
        contentPadding = PaddingValues(horizontal = 8.dp),
        content = content
    )
}

@Composable
fun PaletteSelector(
    selected: AppPalette,
    themeMode: AppTheme,
    customSeed: Int,
    customStyle: PaletteStyle,
    onSelect: (AppPalette) -> Unit,
    onEditCustom: () -> Unit
) {
    val context = LocalContext.current
    val dark = when (themeMode) {
        AppTheme.SYSTEM -> isSystemInDarkTheme()
        AppTheme.LIGHT -> false
        AppTheme.DARK -> true
    }
    fun schemeFor(palette: AppPalette) =
        if (palette == AppPalette.WALLPAPER && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else {
            palette.colorScheme(dark, customSeed, customStyle)
        }
    SettingsExpandableItem(
        title = stringResource(R.string.settings_palette_label),
        subtitle = stringResource(R.string.settings_palette_desc),
        icon = Icons.Default.Palette
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                AppPalette.entries.filter { it.isAvailable }.forEach { palette ->
                    val scheme = remember(palette, dark, customSeed, customStyle) { schemeFor(palette) }
                    PaletteSwatch(
                        primary = scheme.primary,
                        secondary = scheme.secondaryContainer,
                        tertiary = scheme.tertiary,
                        label = stringResource(palette.labelRes),
                        selected = selected == palette,
                        onClick = { onSelect(palette) },
                        onLongClick = if (palette == AppPalette.CUSTOM) onEditCustom else null
                    )
                }
            }
            // The editor entry slides out below the swatches while the custom palette is selected.
            AnimatedVisibility(
                visible = selected == AppPalette.CUSTOM,
                enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeIn(MaterialTheme.motionScheme.slowEffectsSpec()),
                exit = shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeOut(MaterialTheme.motionScheme.slowEffectsSpec())
            ) {
                Column {
                    SettingsItemGap()
                    SettingsClickableItem(
                        title = stringResource(R.string.settings_custom_palette_edit),
                        subtitle = stringResource(R.string.settings_custom_palette_edit_desc),
                        icon = Icons.Default.Edit,
                        onClick = onEditCustom
                    )
                }
            }
        }
    }
}

private class MorphShape(private val morph: Morph, private val progress: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = morph.toPath(progress)
        path.transform(Matrix().apply { setScale(size.width, size.height) })
        return Outline.Generic(path.asComposePath())
    }
}

// Morph is immutable and costly to build, so every cookie shape (one per duplicates card) shares this one.
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val CircleToCookieMorph by lazy { Morph(MaterialShapes.Circle, MaterialShapes.Cookie9Sided) }

@Composable
internal fun animatedCookieShape(cookie: Boolean, animationSpec: FiniteAnimationSpec<Float>): Shape {
    val progress by animateFloatAsState(
        targetValue = if (cookie) 1f else 0f,
        animationSpec = animationSpec,
        label = "cookieMorph"
    )
    return MorphShape(CircleToCookieMorph, progress)
}

@Composable
private fun PaletteSwatch(
    primary: Color,
    secondary: Color,
    tertiary: Color,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val swatchShape = animatedCookieShape(selected, MaterialTheme.motionScheme.slowSpatialSpec())
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .raised(swatchShape, ReliefDepth.LOW)
                .clip(swatchShape)
                .combinedClickable(role = Role.RadioButton, onLongClick = onLongClick, onClick = onClick)
                .border(
                    2.5.dp,
                    if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                    swatchShape
                )
                .padding(5.dp)
                .clip(swatchShape)
        ) {
            SwatchFill(primary, secondary, tertiary)
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun SettingsExpandableItem(
    title: String,
    subtitle: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val chevronRotation by animateFloatAsState(if (expanded) 180f else 0f, animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(), label = "expandChevron")
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SettingsItemIcon(icon, shapeRotation = chevronRotation)
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
            Icon(
                Icons.Default.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.rotate(chevronRotation)
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeIn(MaterialTheme.motionScheme.slowEffectsSpec()),
            exit = shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeOut(MaterialTheme.motionScheme.slowEffectsSpec())
        ) {
            content()
        }
    }
}

@Composable
private fun SwatchFill(primary: Color, secondary: Color, tertiary: Color) {
    Column(modifier = Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth().background(primary))
        Row(Modifier.weight(1f).fillMaxWidth()) {
            Box(Modifier.weight(1f).fillMaxSize().background(secondary))
            Box(Modifier.weight(1f).fillMaxSize().background(tertiary))
        }
    }
}
