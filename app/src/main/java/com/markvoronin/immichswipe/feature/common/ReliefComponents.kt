package com.markvoronin.immichswipe.feature.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.markvoronin.immichswipe.ui.theme.LocalGlassColors
import com.markvoronin.immichswipe.ui.theme.ReliefDepth
import com.markvoronin.immichswipe.ui.theme.animateSunken
import com.markvoronin.immichswipe.ui.theme.hasOwnSurfaces
import com.markvoronin.immichswipe.ui.theme.isGlass
import com.markvoronin.immichswipe.ui.theme.pressed
import com.markvoronin.immichswipe.ui.theme.raised
import com.markvoronin.immichswipe.ui.theme.solidPane

private const val DisabledAlpha = 0.45f

/** An icon button that, in the neumorphic style, stands out of the page and sinks into it when pressed. Glass does the same. */
@Composable
fun AppIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    content: @Composable () -> Unit
) {
    if (!hasOwnSurfaces()) {
        IconButton(onClick = onClick, modifier = modifier, enabled = enabled, interactionSource = interactionSource, content = content)
        return
    }
    val sunken = animateSunken(interactionSource)
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(40.dp)
            .raised(CircleShape, ReliefDepth.MEDIUM, sunken = { sunken.value })
            .clip(CircleShape)
            .clickable(interactionSource, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        val color = MaterialTheme.colorScheme.onSurfaceVariant
        CompositionLocalProvider(LocalContentColor provides if (enabled) color else color.copy(alpha = DisabledAlpha), content)
    }
}

/** A filled button, raised in the neumorphic style and lit in the glass style. Its disabled colors default to the usual muted ones. */
@Composable
fun AppButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.shape,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary,
    disabledContainerColor: Color = Color.Unspecified,
    disabledContentColor: Color = Color.Unspecified,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit
) {
    if (hasOwnSurfaces()) {
        val face = if (enabled) containerColor else disabledContainerColor
        val color = if (enabled) contentColor else disabledContentColor
        ReliefButton(onClick, modifier, enabled, shape, face, color, contentPadding, content)
    } else {
        Button(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            shape = shape,
            colors = ButtonDefaults.buttonColors(containerColor, contentColor, disabledContainerColor, disabledContentColor),
            contentPadding = contentPadding,
            content = content
        )
    }
}

/** An outlined button. In the neumorphic and glass styles its surface has an edge already, so it has no [border]. */
@Composable
fun AppOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.outlinedShape,
    contentColor: Color = MaterialTheme.colorScheme.primary,
    border: BorderStroke? = ButtonDefaults.outlinedButtonBorder(enabled),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit
) {
    if (hasOwnSurfaces()) {
        val color = if (enabled) contentColor else Color.Unspecified
        ReliefButton(onClick, modifier, enabled, shape, Color.Unspecified, color, contentPadding, content)
    } else {
        OutlinedButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            shape = shape,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = contentColor),
            border = border,
            contentPadding = contentPadding,
            content = content
        )
    }
}

@Composable
private fun ReliefButton(
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    shape: Shape,
    face: Color,
    contentColor: Color,
    contentPadding: PaddingValues,
    content: @Composable RowScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val sunken = animateSunken(interactionSource)
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .defaultMinSize(ButtonDefaults.MinWidth, ButtonDefaults.MinHeight)
            .raised(shape, ReliefDepth.MEDIUM, face, sunken = { sunken.value })
            .clip(shape)
            .clickable(interactionSource, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(contentPadding),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val color = contentColor.takeOrElse { MaterialTheme.colorScheme.onSurface.copy(alpha = DisabledAlpha) }
        CompositionLocalProvider(LocalContentColor provides color) {
            ProvideTextStyle(MaterialTheme.typography.labelLarge) { content() }
        }
    }
}

/** A knob sliding in a sunken track, which fills with the accent color when [checked]. */
@Composable
internal fun ReliefSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val trackColor by animateColorAsState(
        targetValue = if (checked) scheme.primary else LocalGlassColors.current?.well ?: scheme.background,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "switchTrack"
    )
    // Off, the knob is darker than its track, as relief alone is hard to make out at this size.
    val knobColor by animateColorAsState(
        targetValue = if (checked) scheme.onPrimary else scheme.outlineVariant,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "switchKnobColor"
    )
    val knobOffset by animateDpAsState(
        targetValue = if (checked) 24.dp else 4.dp,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "switchKnob"
    )
    val toggle = if (onCheckedChange == null) {
        Modifier
    } else {
        Modifier
            .minimumInteractiveComponentSize()
            .toggleable(value = checked, interactionSource = null, indication = null, role = Role.Switch, onValueChange = onCheckedChange)
    }
    Box(
        modifier = modifier
            .then(toggle)
            .size(width = 52.dp, height = 32.dp)
            .pressed(CircleShape, ReliefDepth.LOW, face = trackColor),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            Modifier
                .offset { IntOffset(knobOffset.roundToPx(), 0) }
                .size(24.dp)
                .raised(CircleShape, ReliefDepth.LOW, face = knobColor)
        )
    }
}

/** A sunken well, in which a dot in the accent color pops up when [selected]. */
@Composable
internal fun ReliefRadioButton(selected: Boolean, modifier: Modifier = Modifier) {
    val scale = animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "radioDot"
    )
    Box(modifier = modifier.size(24.dp).pressed(CircleShape, ReliefDepth.LOW), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(12.dp)
                .graphicsLayer {
                    scaleX = scale.value.coerceAtLeast(0f)
                    scaleY = scale.value.coerceAtLeast(0f)
                }
                .background(MaterialTheme.colorScheme.primary, CircleShape)
        )
    }
}

/** A dropdown menu, which is a raised panel in the neumorphic style and a nearly solid pane in the glass style. */
@Composable
internal fun AppDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = MenuDefaults.shape,
    containerColor: Color = MenuDefaults.containerColor,
    tonalElevation: Dp = MenuDefaults.TonalElevation,
    shadowElevation: Dp = MenuDefaults.ShadowElevation,
    border: BorderStroke? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    if (hasOwnSurfaces()) {
        // The menu cuts off what is outside its bounds, so the panel leaves a margin for its relief inside them.
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = onDismissRequest,
            modifier = modifier,
            offset = DpOffset(-MenuMargin, 0.dp),
            shape = RectangleShape,
            containerColor = Color.Transparent,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MenuMargin, vertical = MenuMargin / 2) // The menu adds 8dp above and below.
                    .then(if (isGlass()) Modifier.solidPane(shape, ReliefDepth.MEDIUM) else Modifier.raised(shape, ReliefDepth.MEDIUM))
                    .padding(vertical = 16.dp),
                content = content
            )
        }
    } else {
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = onDismissRequest,
            modifier = modifier,
            shape = shape,
            containerColor = containerColor,
            tonalElevation = tonalElevation,
            shadowElevation = shadowElevation,
            border = border,
            content = content
        )
    }
}

private val MenuMargin = 16.dp

/** A knob sliding along a groove, which fills with the accent color up to it. [value] runs from 0 to 1. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReliefSlider(value: Float, onValueChange: (Float) -> Unit, onValueChangeFinished: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val isGlass = isGlass() // The track would show through a knob of glass.
    // Same wiring as the value-based Slider overload, which has no slots.
    val state = remember { SliderState(value) }
    state.value = value
    Slider(
        state = state,
        onValueChange = onValueChange,
        onValueChangeFinished = onValueChangeFinished,
        modifier = modifier,
        thumb = {
            Box(
                Modifier
                    .size(28.dp)
                    .raised(CircleShape, ReliefDepth.MEDIUM, face = if (isGlass) scheme.primary else Color.Unspecified)
                    .padding(9.dp)
                    .background(if (isGlass) scheme.onPrimary else scheme.primary, CircleShape)
            )
        },
        track = { ReliefProgressBar(value, scheme.primary, Modifier.fillMaxWidth().clearAndSetSemantics {}, height = 12.dp) }
    )
}

/** A linear progress bar running in a groove. */
@Composable
internal fun ReliefProgressBar(progress: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 8.dp) {
    Box(
        modifier = modifier
            .height(height)
            .pressed(CircleShape, ReliefDepth.LOW)
            .padding(1.5.dp)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(progress.coerceIn(0f, 1f), 0f..1f) }
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .clip(CircleShape)
                .raised(CircleShape, ReliefDepth.LOW, face = color)
        )
    }
}

/** A small count in a pill: sunken in the neumorphic style, a chip in the glass style, and as is in the standard one. */
@Composable
internal fun Modifier.countPill(): Modifier {
    val pill = when {
        isGlass() -> raised(CircleShape, ReliefDepth.LOW)
        hasOwnSurfaces() -> pressed(CircleShape, ReliefDepth.LOW)
        else -> return this
    }
    return pill.padding(horizontal = 10.dp, vertical = 3.dp)
}

