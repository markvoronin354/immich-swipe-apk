package com.markvoronin.immichswipe.feature.settings.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.CarouselDefaults
import androidx.compose.material3.carousel.CarouselItemScope
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.markvoronin.immichswipe.R
import com.markvoronin.immichswipe.core.GlassBackground
import com.markvoronin.immichswipe.ui.theme.LocalPagePhoto
import com.markvoronin.immichswipe.ui.theme.ReliefDepth
import com.markvoronin.immichswipe.ui.theme.glassPage
import com.markvoronin.immichswipe.ui.theme.raised
import com.markvoronin.immichswipe.ui.theme.raisedBackground
import kotlinx.coroutines.launch

/**
 * Offers the backgrounds of the glass style in a carousel, each as a small page with its name on a pane. The user's own
 * photo is picked the first time it is chosen, and replaced when it is tapped again.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun GlassBackgroundSelector(selected: GlassBackground, onSelect: (GlassBackground) -> Unit, onPickPhoto: () -> Unit) {
    val hasPhoto = LocalPagePhoto.current != null
    val backgrounds = GlassBackground.entries
    val carousel = rememberCarouselState(initialItem = selected.ordinal) { backgrounds.size }
    val scope = rememberCoroutineScope()
    val scrollSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    Column {
        SettingsItemGap()
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            SettingsItemIcon(Icons.Default.Wallpaper)
            Spacer(Modifier.width(16.dp))
            Column {
                Text(
                    text = stringResource(R.string.settings_background_label),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.settings_background_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }
        HorizontalMultiBrowseCarousel(
            state = carousel,
            preferredItemWidth = 132.dp,
            itemSpacing = 8.dp,
            flingBehavior = CarouselDefaults.multiBrowseFlingBehavior(carousel),
            // Not as content padding, which lets the tiles run into the edge of the pane.
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp).height(176.dp).selectableGroup()
        ) { index ->
            val background = backgrounds[index]
            val isSelected = selected == background
            val picksPhoto = background == GlassBackground.PHOTO && (isSelected || !hasPhoto)
            BackgroundTile(
                background = background,
                selected = isSelected,
                picksPhoto = picksPhoto,
                onClick = {
                    scope.launch { carousel.animateScrollToItem(index, scrollSpec) }
                    if (picksPhoto) onPickPhoto() else onSelect(background)
                }
            )
        }
    }
}

/** Rounds its corners by what [corner] is at the moment. The carousel keeps the first shape it is given for an item. */
private class MorphingCorners(private val corner: () -> Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        RoundedCornerShape(corner().coerceAtLeast(0.dp)).createOutline(size, layoutDirection, density)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CarouselItemScope.BackgroundTile(
    background: GlassBackground,
    selected: Boolean,
    picksPhoto: Boolean,
    onClick: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val corner = animateDpAsState(
        targetValue = if (isPressed) 14.dp else if (selected) 52.dp else 26.dp,
        animationSpec = motion.fastSpatialSpec(),
        label = "backgroundCorner"
    )
    val shape = remember { MorphingCorners { corner.value } }
    val border = if (selected) BorderStroke(3.dp, scheme.onSurface) else BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.4f))
    // The carousel narrows a tile by covering its sides, so what is on it moves along with the middle of what is left.
    val centered = Modifier.graphicsLayer {
        translationX = carouselItemDrawInfo.run { if (size > 0f) maskRect.center.x - maxSize / 2 else 0f }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .maskClip(shape)
            .glassPage(background = background)
            .maskBorder(border, shape)
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.RadioButton,
                onClick = onClick
            )
    ) {
        SelectionBadge(selected, picksPhoto, Modifier.align(Alignment.Center).then(centered))
        Text(
            text = stringResource(background.labelRes),
            style = MaterialTheme.typography.labelLarge,
            color = scheme.onSurface,
            maxLines = 1,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .then(centered)
                .graphicsLayer {
                    // Gone before the tile gets too narrow for it.
                    alpha = ((carouselItemDrawInfo.size - NameHidden.toPx()) / (NameShown - NameHidden).toPx()).coerceIn(0f, 1f)
                }
                .padding(bottom = 16.dp)
                .raised(CircleShape, ReliefDepth.LOW)
                .padding(horizontal = 14.dp, vertical = 6.dp)
        )
    }
}

private val NameHidden = 72.dp
private val NameShown = 92.dp

/** Spins in with a check on the chosen background. The photo's shows that a tap picks one instead. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SelectionBadge(selected: Boolean, picksPhoto: Boolean, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val shown by animateFloatAsState(
        targetValue = if (selected || picksPhoto) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "backgroundBadge"
    )
    if (shown <= 0f) return
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = shown
                scaleY = shown
                rotationZ = (shown - 1f) * 120f
            }
            .size(40.dp)
            .raisedBackground(if (selected) scheme.primary else scheme.secondaryContainer, MaterialShapes.Cookie9Sided.toShape()),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (picksPhoto) Icons.Default.AddPhotoAlternate else Icons.Default.Check,
            contentDescription = if (picksPhoto) stringResource(R.string.settings_background_choose_photo) else null,
            tint = if (selected) scheme.onPrimary else scheme.onSecondaryContainer,
            modifier = Modifier.size(20.dp)
        )
    }
}
