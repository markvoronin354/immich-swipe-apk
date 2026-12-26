package com.markvoronin.immichswipe.feature.swipe.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.markvoronin.immichswipe.R
import com.markvoronin.immichswipe.feature.common.SolidShapeLoadingIndicator
import com.markvoronin.immichswipe.feature.swipe.SwipeUiState
import com.markvoronin.immichswipe.feature.swipe.utils.MaterialGreen
import com.markvoronin.immichswipe.feature.swipe.utils.MaterialRed
import com.markvoronin.immichswipe.ui.theme.ReliefDepth
import com.markvoronin.immichswipe.ui.theme.asIcon
import com.markvoronin.immichswipe.ui.theme.pressed
import com.markvoronin.immichswipe.ui.theme.raised
import com.markvoronin.immichswipe.ui.theme.reliefContainerColor
import kotlin.math.abs

// How fast (in scale per second) a landing photo knocks its badge up; the spring brings it back.
private const val BUMP_VELOCITY = 12f

// Shared by the progress ring and the fetching spinner, so nothing shifts when they crossfade.
private val LeadingIndicatorSize = 22.dp

@Composable
internal fun SwipeHeader(
    uiState: SwipeUiState,
    counterFlights: CounterFlightState,
    summaryTransition: SummaryTransition,
    onSummaryClick: () -> Unit,
    horizontalPadding: Dp,
    infoFontSize: TextUnit = 13.sp,
    iconSize: Dp = 20.dp
) {
    val animatedProgress by animateFloatAsState(
        targetValue = uiState.progress,
        animationSpec = MaterialTheme.motionScheme.slowSpatialSpec(),
        label = "ProgressBarAnimation"
    )
    val isFetching = (uiState.isFetchingAssets || uiState.isLoading) && uiState.assets.isNotEmpty()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 2.dp)
            .height(44.dp)
            .summarySource(summaryTransition, summaryTransition.pill)
            .raised(RoundedCornerShape(HeaderPillCorner))
            .clip(RoundedCornerShape(HeaderPillCorner))
            // The card's container color: on custom palettes surfaceVariant equals the ring's track color.
            .background(reliefContainerColor(CardDefaults.cardColors().containerColor))
            .clickable { onSummaryClick() }
            .padding(start = 12.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Crossfade(
            targetState = isFetching,
            modifier = Modifier.weight(1f),
            animationSpec = MaterialTheme.motionScheme.slowEffectsSpec(),
            label = "HeaderLeadingContent"
        ) { fetching ->
            if (fetching) {
                FetchingAssetsIndicator(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = infoFontSize
                )
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier.size(LeadingIndicatorSize).pressed(CircleShape, ReliefDepth.LOW),
                        strokeWidth = 3.dp,
                        trackColor = reliefContainerColor(MaterialTheme.colorScheme.outlineVariant),
                        gapSize = 0.dp
                    )
                    RemainingInfo(
                        remainingText = pluralStringResource(R.plurals.swipe_remaining_left, uiState.remainingCount, uiState.remainingCount),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = infoFontSize
                    )
                }
            }
        }

        // Delete first, keep second: the same order as the swipe directions.
        CountBadge(
            count = counterFlights.landedCount(HeaderCount.DELETED, uiState.deletedCount, uiState.decisions),
            description = "${uiState.deletedCount} ${stringResource(R.string.swipe_delete)}",
            icon = Icons.Default.Delete,
            color = MaterialRed,
            iconModifier = Modifier.onPlaced { counterFlights.targets[HeaderCount.DELETED] = it },
            landings = counterFlights.landingsIn(HeaderCount.DELETED)
        )
        Spacer(Modifier.width(10.dp))
        CountBadge(
            count = counterFlights.landedCount(HeaderCount.KEPT, uiState.allKeptCount, uiState.decisions),
            description = "${uiState.allKeptCount} ${stringResource(R.string.swipe_keep)}",
            icon = Icons.Default.CheckCircle,
            color = MaterialGreen,
            iconModifier = Modifier.onPlaced { counterFlights.targets[HeaderCount.KEPT] = it },
            landings = counterFlights.landingsIn(HeaderCount.KEPT)
        )
        Spacer(Modifier.width(12.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.List,
            contentDescription = null,
            modifier = Modifier.size(iconSize),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** An icon with a count. It bumps each time [landings] goes up. */
@Composable
fun CountBadge(
    count: Int,
    description: String,
    icon: ImageVector,
    color: Color,
    iconModifier: Modifier = Modifier,
    landings: Int = 0
) {
    val bump = remember { Animatable(1f) }
    val bumpSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    var seenLandings by remember { mutableIntStateOf(landings) }
    LaunchedEffect(landings) {
        if (landings > seenLandings) {
            seenLandings = landings
            bump.animateTo(1f, bumpSpec, initialVelocity = BUMP_VELOCITY)
        }
    }

    Row(
        modifier = Modifier
            .clearAndSetSemantics { contentDescription = description }
            .graphicsLayer {
                scaleX = bump.value
                scaleY = bump.value
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = iconModifier.size(16.dp),
            tint = color.asIcon()
        )
        Spacer(Modifier.width(4.dp))
        RollingCount(count)
    }
}

/** A number whose changed digits roll when it goes up or down by one, and crossfade on bigger jumps. */
@Composable
private fun RollingCount(count: Int) {
    val spatialSpec = MaterialTheme.motionScheme.fastSpatialSpec<IntOffset>()
    val effectsSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val length = "%,d".format(count).length

    // Digits read left to right in every language.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row {
            for (place in length - 1 downTo 0) {
                // Counted from the right, so the ones stay the ones when the number gets longer.
                key(place) {
                    AnimatedContent(
                        targetState = count,
                        transitionSpec = {
                            if (abs(targetState - initialState) == 1) {
                                val direction = targetState - initialState
                                (slideInVertically(spatialSpec) { it * direction } + fadeIn(effectsSpec)) togetherWith
                                    (slideOutVertically(spatialSpec) { -it * direction } + fadeOut(effectsSpec))
                            } else {
                                fadeIn(effectsSpec) togetherWith fadeOut(effectsSpec)
                            }
                        },
                        contentKey = { it.digitAt(place) },
                        label = "CountDigit"
                    ) { shown ->
                        Text(
                            text = shown.digitAt(place),
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
            }
        }
    }
}

/** The character [place] positions from the right of the formatted number, group separators included. */
private fun Int.digitAt(place: Int): String {
    val text = "%,d".format(this)
    return text.getOrNull(text.lastIndex - place)?.toString().orEmpty()
}

@Composable
fun RemainingInfo(
    remainingText: String,
    color: Color,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 13.sp
) {
    Text(
        text = remainingText,
        style = MaterialTheme.typography.labelSmall,
        fontSize = fontSize,
        fontWeight = FontWeight.Bold,
        color = color,
        modifier = modifier
    )
}

@Composable
fun FetchingAssetsIndicator(
    color: Color,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 13.sp,
    iconSize: Dp = LeadingIndicatorSize
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SolidShapeLoadingIndicator(
            size = iconSize,
            color = color
        )
        Text(
            text = stringResource(R.string.swipe_fetching_assets),
            style = MaterialTheme.typography.labelSmall,
            fontSize = fontSize,
            color = color,
            fontWeight = FontWeight.Bold
        )
    }
}
