package com.markvoronin.immichswipe.feature.home.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.markvoronin.immichswipe.R
import com.markvoronin.immichswipe.ui.theme.GlassSpike
import com.markvoronin.immichswipe.ui.theme.isNeumorphic
import com.markvoronin.immichswipe.ui.theme.raised
import com.markvoronin.immichswipe.ui.theme.reliefContainerColor
import com.markvoronin.immichswipe.ui.theme.spikePane

@Composable
fun ScrollToTopButton(
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = null,
) {
    val motionScheme = MaterialTheme.motionScheme
    val slideSpec = motionScheme.defaultSpatialSpec<IntOffset>()
    val fadeSpec = motionScheme.defaultEffectsSpec<Float>()

    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = slideInVertically(slideSpec) { it * 2 } + fadeIn(fadeSpec),
        exit = slideOutVertically(slideSpec) { it * 2 } + fadeOut(fadeSpec)
    ) {
        val shape = FloatingActionButtonDefaults.shape
        val tint = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.35f)
        val surface = if (GlassSpike.fab && backdrop != null) {
            Modifier
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { shape },
                    highlight = null,
                    shadow = null,
                    effects = { blur(16.dp.toPx()) }
                )
                .spikePane(shape, tint)
        } else {
            Modifier.raised(shape, face = MaterialTheme.colorScheme.primaryContainer)
        }
        FloatingActionButton(
            onClick = onClick,
            modifier = Modifier
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
                .then(surface),
            containerColor = reliefContainerColor(MaterialTheme.colorScheme.primaryContainer),
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            elevation = if (isNeumorphic()) FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp) else FloatingActionButtonDefaults.elevation()
        ) {
            Icon(
                imageVector = Icons.Default.ArrowUpward,
                contentDescription = stringResource(R.string.home_scroll_to_top)
            )
        }
    }
}
