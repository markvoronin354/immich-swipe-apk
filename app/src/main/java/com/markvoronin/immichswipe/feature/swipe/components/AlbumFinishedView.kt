package com.markvoronin.immichswipe.feature.swipe.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import com.kyant.backdrop.backdrops.layerBackdrop
import com.markvoronin.immichswipe.R
import com.markvoronin.immichswipe.domain.model.Asset
import com.markvoronin.immichswipe.feature.common.AppButton
import com.markvoronin.immichswipe.feature.common.CascadeClock
import com.markvoronin.immichswipe.feature.common.cascadeIn
import com.markvoronin.immichswipe.feature.swipe.SwipeDecision
import com.markvoronin.immichswipe.feature.swipe.SwipeUiState
import com.markvoronin.immichswipe.feature.swipe.utils.formatSize
import com.markvoronin.immichswipe.ui.theme.ReliefDepth
import com.markvoronin.immichswipe.ui.theme.frostedPane
import com.markvoronin.immichswipe.ui.theme.isGlass
import com.markvoronin.immichswipe.ui.theme.paneContainerColor
import com.markvoronin.immichswipe.ui.theme.raised
import com.markvoronin.immichswipe.ui.theme.rememberFrostBackdrop
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val MAX_FAN_PHOTOS = 5
private const val FAN_STAGGER_MS = 50L

// Where the rest joins in while the photos fan out, in steps of the cascade.
private const val TITLE_STEP = 3
private const val STATS_STEP = 5
private const val BUTTON_STEP = 7
private const val STATS_DELAY_MS = 250L

/** How far the outer photos of the open fan reach below the middle one, at most. */
private val FanOverhang = 56.dp

/**
 * Up to [max] photos to fan out, spread evenly over the album. Kept photos come first; the ones marked for
 * deletion are only used when nothing was kept. Locked photos never show.
 */
internal fun finishedAlbumPhotos(
    assets: List<Asset>,
    decisions: Map<String, SwipeDecision>,
    max: Int = MAX_FAN_PHOTOS
): List<Asset> {
    val visible = assets.filter { !it.isLocked && decisions[it.id] != SwipeDecision.LOCK }
    val pool = visible.filter { decisions[it.id] != SwipeDecision.DELETE }.ifEmpty { visible }
    if (pool.size <= max) return pool
    if (max == 1) return pool.take(1)
    return List(max) { pool[it * (pool.size - 1) / (max - 1)] }
}

/** Shown in place of the cards once the album is sorted. Plays its entrance only right after the last swipe. */
@Composable
fun AlbumFinishedView(
    uiState: SwipeUiState,
    onShown: () -> Unit,
    onSyncClick: () -> Unit,
    modifier: Modifier = Modifier,
    syncButtonModifier: Modifier = Modifier
) {
    val play = remember { uiState.hasJustFinishedAlbum }
    LaunchedEffect(Unit) { if (play) onShown() }
    val cascade = remember { CascadeClock(finished = !play) }
    LaunchedEffect(cascade) { cascade.play() }

    val photos = remember(uiState.assets, uiState.decisions) {
        finishedAlbumPhotos(uiState.assets, uiState.decisions)
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        // The open fan is about three photos wide; the height share leaves room for the text and the button.
        val photoSize = min(maxWidth / 3.1f, maxHeight * 0.32f).coerceIn(56.dp, 152.dp)
        var fanCenter by remember { mutableStateOf<Offset?>(null) }
        val trackCenter = Modifier.onGloballyPositioned { fanCenter = it.boundsInRoot().center }
        // First, so it stays behind the photos and the text.
        if (play) ConfettiBurst(originInRoot = { fanCenter }, modifier = Modifier.matchParentSize())
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(24.dp)
        ) {
            if (photos.isEmpty()) {
                Icon(
                    imageVector = Icons.Default.Celebration,
                    contentDescription = null,
                    modifier = trackCenter.size(80.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(16.dp))
                FinishedTitle(Modifier.cascadeIn(cascade, TITLE_STEP))
            } else {
                // Negative spacing: the title covers just the foot of the fan, however many lines it takes.
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy((-24).dp)
                ) {
                    val backdrop = rememberFrostBackdrop()
                    // What the title blurs has to include the photos' corners, which reach out of the fan's own bounds.
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .overhanging(FanOverhang)
                            .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)
                            .padding(bottom = FanOverhang),
                        contentAlignment = Alignment.Center
                    ) {
                        PhotoFan(
                            photos = photos,
                            uiState = uiState,
                            photoSize = photoSize,
                            play = play,
                            modifier = trackCenter
                        )
                    }
                    // On its own surface, so it stays readable over any photo.
                    val titleShape = RoundedCornerShape(28.dp)
                    val isGlass = isGlass()
                    Surface(
                        modifier = Modifier.cascadeIn(cascade, TITLE_STEP).frostedPane(backdrop, titleShape, isReadable = true),
                        shape = titleShape,
                        color = paneContainerColor(MaterialTheme.colorScheme.primaryContainer),
                        contentColor = with(MaterialTheme.colorScheme) { if (isGlass) onSurface else onPrimaryContainer }
                    ) {
                        FinishedTitle(Modifier.padding(horizontal = 20.dp, vertical = 10.dp))
                    }
                }
            }
            if (uiState.processedCount > 0) {
                Spacer(Modifier.height(24.dp))
                FinishedStats(uiState = uiState, play = play, modifier = Modifier.cascadeIn(cascade, STATS_STEP))
            }
            Spacer(Modifier.height(32.dp))
            AppButton(
                onClick = onSyncClick,
                // Inside, as the summary grows out of where the button ends up.
                modifier = syncButtonModifier.cascadeIn(cascade, BUTTON_STEP),
                shape = RoundedCornerShape(SyncButtonCorner),
                contentPadding = PaddingValues(horizontal = 32.dp, vertical = 12.dp)
            ) {
                Icon(Icons.Default.Sync, contentDescription = null)
                Spacer(Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.swipe_sync_changes),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/** Lets the lowest [height] of this reach over what comes below it. */
private fun Modifier.overhanging(height: Dp) = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, (placeable.height - height.roundToPx()).coerceAtLeast(0)) { placeable.place(0, 0) }
}

@Composable
private fun FinishedTitle(modifier: Modifier = Modifier) {
    Text(
        text = stringResource(R.string.swipe_congratulations),
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        modifier = modifier
    )
}

@Composable
private fun PhotoFan(
    photos: List<Asset>,
    uiState: SwipeUiState,
    photoSize: Dp,
    play: Boolean,
    modifier: Modifier = Modifier
) {
    val spec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    // 0 is a closed stack, 1 the open fan.
    val openings = remember { List(MAX_FAN_PHOTOS) { Animatable(if (play) 0f else 1f) } }
    LaunchedEffect(Unit) {
        if (!play) return@LaunchedEffect
        // delay() ignores the system's animation speed, so scale it here: no stagger with animations off.
        val durationScale = coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
        openings.forEachIndexed { index, opening ->
            launch {
                delay((index * FAN_STAGGER_MS * durationScale).toLong())
                opening.animateTo(1f, spec)
            }
        }
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        photos.forEachIndexed { index, asset ->
            key(asset.id) {
                val fromCenter = index - (photos.size - 1) / 2f
                FanPhoto(
                    asset = asset,
                    baseUrl = uiState.baseUrl.removeSuffix("/"),
                    rotation = uiState.localRotations[asset.id] ?: asset.rotation,
                    modifier = Modifier
                        .size(photoSize)
                        .graphicsLayer {
                            val open = openings[index].value
                            transformOrigin = TransformOrigin(0.5f, 1f)
                            rotationZ = fromCenter * 10f * open
                            translationX = fromCenter * size.width * 0.3f * open
                            translationY = fromCenter * fromCenter * size.height * 0.04f * open
                            val scale = 0.7f + 0.3f * open
                            scaleX = scale
                            scaleY = scale
                            alpha = open.coerceIn(0f, 1f)
                        }
                )
            }
        }
    }
}

@Composable
private fun FanPhoto(asset: Asset, baseUrl: String, rotation: Int, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Box(
        modifier = modifier
            .raised(RoundedCornerShape(19.dp), ReliefDepth.LOW)
            // An edge in the background color separates overlapping photos, like the white edge of a print.
            .background(MaterialTheme.colorScheme.background, RoundedCornerShape(19.dp))
            .padding(3.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
    ) {
        if (baseUrl.isNotEmpty()) {
            // The timeline's URL, so the photos are usually cached already.
            val request = remember(asset.id, baseUrl) {
                ImageRequest.Builder(context)
                    .data("$baseUrl/api/assets/${asset.id}/thumbnail?format=WEBP&size=thumbnail&edited=true")
                    .crossfade(true)
                    .precision(Precision.INEXACT)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { rotationZ = rotation.toFloat() }
            )
        }
    }
}

@Composable
private fun FinishedStats(uiState: SwipeUiState, play: Boolean, modifier: Modifier = Modifier) {
    val spec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    val countUp = remember { Animatable(if (play) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (!play) return@LaunchedEffect
        // Counts once it can be seen. Scaled like the fan's stagger.
        delay((STATS_DELAY_MS * (coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f)).toLong())
        countUp.animateTo(1f, spec)
    }

    // These walk every decision, so they are not read again on each frame of the count.
    val deletedCount = remember(uiState.decisions) { uiState.deletedCount }
    val keptCount = remember(uiState.decisions) { uiState.allKeptCount }
    val deletedSize = remember(uiState.decisions, uiState.assetSizes, uiState.assets) { uiState.deletedSize }
    val isEstimated = remember(uiState.decisions, uiState.assetSizes, uiState.assets, uiState.remoteTotalCount) {
        uiState.isDeletedSizeEstimated
    }

    Row(
        modifier = modifier.widthIn(max = 420.dp).fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        CountUpStat(
            label = stringResource(R.string.swipe_finished_to_delete),
            progress = { countUp.value },
            modifier = Modifier.weight(1f)
        ) { "%,d".format((deletedCount * it).toInt()) }
        CountUpStat(
            label = pluralStringResource(R.plurals.swipe_finished_kept, keptCount),
            progress = { countUp.value },
            modifier = Modifier.weight(1f)
        ) { "%,d".format((keptCount * it).toInt()) }
        // Also hidden when no deleted photo has a known size: "0 KB to free up" would be wrong.
        if (deletedSize > 0) {
            CountUpStat(
                label = stringResource(R.string.swipe_finished_to_free),
                progress = { countUp.value },
                modifier = Modifier.weight(1f)
            ) {
                val size = formatSize((deletedSize * it.toDouble()).toLong())
                if (isEstimated) "~ $size" else size
            }
        }
    }
}

/** A number over its label. [text] gives the number at a progress of 0 to 1; screen readers only get the final one. */
@Composable
private fun CountUpStat(
    label: String,
    progress: () -> Float,
    modifier: Modifier = Modifier,
    text: @Composable (Float) -> String
) {
    val description = "${text(1f)} $label"
    Column(
        modifier = modifier.clearAndSetSemantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = text(progress().coerceIn(0f, 1f)),
            style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Preview(showBackground = true, widthDp = 380, heightDp = 520)
@Composable
private fun AlbumFinishedViewPreview() {
    val assets = List(8) { Asset(id = "$it", ownerId = "", fileCreatedAt = "", type = "IMAGE") }
    MaterialTheme {
        AlbumFinishedView(
            uiState = SwipeUiState(
                assets = assets,
                remoteTotalCount = assets.size,
                currentIndex = assets.size,
                decisions = assets.associate { it.id to if (it.id < "3") SwipeDecision.DELETE else SwipeDecision.KEEP },
                assetSizes = mapOf("0" to 48_000_000L, "1" to 5_200_000L)
            ),
            onShown = {},
            onSyncClick = {}
        )
    }
}
