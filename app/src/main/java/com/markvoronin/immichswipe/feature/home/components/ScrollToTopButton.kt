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
import com.markvoronin.immichswipe.R
import com.markvoronin.immichswipe.ui.theme.frostedPane
import com.markvoronin.immichswipe.ui.theme.hasOwnSurfaces
import com.markvoronin.immichswipe.ui.theme.isGlass
import com.markvoronin.immichswipe.ui.theme.raised
import com.markvoronin.immichswipe.ui.theme.reliefContainerColor

@Composable
fun ScrollToTopButton(
    visible: Boolean,
    onClick: () -> Unit,
    /** What is behind the button, for the glass style to blur. */
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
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
        val surface = if (isGlass()) {
            Modifier.frostedPane(backdrop, shape)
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
            elevation = if (hasOwnSurfaces()) FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp) else FloatingActionButtonDefaults.elevation()
        ) {
            Icon(
                imageVector = Icons.Default.ArrowUpward,
                contentDescription = stringResource(R.string.home_scroll_to_top)
            )
        }
    }
}
