package com.markvoronin.immichswipe.feature.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.markvoronin.immichswipe.R
import com.markvoronin.immichswipe.ui.theme.hasOwnSurfaces

/**
 * A plain header row each screen draws itself, so it moves with the page during navigation. It has no container
 * of its own: the page background shows through, so a theme change reaches it in the same frame as the page.
 */
@Composable
fun AppTopBar(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    backIcon: ImageVector = Icons.AutoMirrored.Filled.ArrowBack,
    backDescription: String = stringResource(R.string.common_back),
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .height(64.dp)
            // Raised buttons line up with the cards below by their edge, plain ones by their icon.
            .padding(horizontal = if (hasOwnSurfaces()) 12.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            AppIconButton(onClick = onBack) {
                Icon(
                    imageVector = backIcon,
                    contentDescription = backDescription,
                    tint = colors.onSurface,
                )
            }
            if (hasOwnSurfaces()) Spacer(Modifier.width(8.dp))
        } else {
            Spacer(Modifier.width(if (hasOwnSurfaces()) 4.dp else 12.dp))
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .height(40.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            CompositionLocalProvider(LocalContentColor provides colors.onSurface) { title() }
        }
        CompositionLocalProvider(LocalContentColor provides colors.onSurfaceVariant) { actions() }
    }
}

@Composable
fun AppTopBarTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

@Composable
fun ResetActionButton(onClick: () -> Unit) {
    AppIconButton(onClick = onClick) {
        Icon(
            imageVector = Icons.Default.RestartAlt,
            contentDescription = stringResource(R.string.swipe_reset_button),
            tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f)
        )
    }
}
