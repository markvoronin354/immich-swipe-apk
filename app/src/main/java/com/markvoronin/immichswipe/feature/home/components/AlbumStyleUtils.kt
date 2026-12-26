package com.markvoronin.immichswipe.feature.home.components

import android.graphics.ComposeShader
import android.graphics.PorterDuff
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesomeMotion
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.RadialGradientShader
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import com.markvoronin.immichswipe.R
import com.markvoronin.immichswipe.domain.model.Album
import com.markvoronin.immichswipe.feature.common.AppButton
import com.markvoronin.immichswipe.ui.theme.ReliefDepth
import com.markvoronin.immichswipe.ui.theme.hasOwnSurfaces
import com.markvoronin.immichswipe.ui.theme.isGlass
import com.markvoronin.immichswipe.ui.theme.pressed
import com.markvoronin.immichswipe.ui.theme.reliefContainerColor

@Composable
fun ErrorView(
    error: String,
    modifier: Modifier = Modifier,
    onRetry: () -> Unit
) {
    val isNetworkError = error.contains("Unable to resolve host", ignoreCase = true) ||
            error.contains("UnknownHostException", ignoreCase = true) ||
            error.contains("No address associated with hostname", ignoreCase = true) ||
            error.contains("Failed to connect", ignoreCase = true) ||
            error.contains("NetworkError", ignoreCase = true) ||
            error.contains("timeout", ignoreCase = true)

    val icon = if (isNetworkError) Icons.Outlined.WifiOff else Icons.Outlined.ErrorOutline

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.widthIn(max = 360.dp)
        ) {
            // Circle Icon Container
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f),
                modifier = Modifier.size(72.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            // Error Title
            Text(
                text = stringResource(R.string.home_error_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(12.dp))

            // Error Details Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = reliefContainerColor(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f)),
                border = if (hasOwnSurfaces()) null else BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth().pressed(RoundedCornerShape(16.dp), ReliefDepth.MEDIUM)
            ) {
                Text(
                    text = error.ifBlank { stringResource(R.string.login_error_unknown) },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }

            Spacer(Modifier.height(24.dp))

            // Retry Button
            AppButton(
                onClick = onRetry,
                shape = RoundedCornerShape(100.dp),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.home_retry_button),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}


fun virtualCollectionIcon(albumId: String): ImageVector = when (albumId) {
    Album.VIRTUAL_ALL_ID -> Icons.Default.AutoAwesomeMotion
    Album.VIRTUAL_ORPHANS_ID -> Icons.Default.Extension
    Album.VIRTUAL_DUPLICATES_ID -> Icons.Default.ContentCopy
    else -> Icons.Default.PhotoLibrary
}

private fun virtualCollectionColors(albumId: String): List<Color> = when (albumId) {
    Album.VIRTUAL_ALL_ID -> listOf(Color(0xFFf6d365), Color(0xFFfda085))
    Album.VIRTUAL_ORPHANS_ID -> listOf(Color(0xFF84fab0), Color(0xFF8fd3f4))
    Album.VIRTUAL_DUPLICATES_ID -> listOf(Color(0xFFff758c), Color(0xFFff7eb3))
    else -> listOf(Color.Gray, Color.DarkGray)
}

/**
 * The background of a special collection's tile. In the list on dark glass it is a light in the collection's colors that
 * fades out towards the edges of the pane behind it; that turns solid on the way to the grid, where text is on it.
 */
@Composable
internal fun Modifier.virtualCollectionBackground(albumId: String, isInGrid: Boolean): Modifier {
    val solid = remember(albumId) { Brush.linearGradient(virtualCollectionColors(albumId)) }
    val isDark = MaterialTheme.colorScheme.background.luminance() <= 0.5f
    if (!isGlass() || !isDark) return background(solid)
    val glow = remember(albumId) { GlowBrush(virtualCollectionColors(albumId)) }
    val layout = LocalAlbumLayoutScope.current
    return drawBehind {
        val arrival = layout?.arrival?.coerceIn(0f, 1f) ?: 1f
        val solidity = if (isInGrid) arrival else 1f - arrival
        if (solidity < 1f) drawRect(glow)
        if (solidity > 0f) drawRect(solid, alpha = solidity)
    }
}

private class GlowBrush(private val colors: List<Color>) : ShaderBrush() {
    override fun createShader(size: Size): Shader {
        val center = Offset(size.width / 2, size.height / 2)
        val light = LinearGradientShader(Offset.Zero, Offset(size.width, size.height), colors)
        val fade = RadialGradientShader(
            center = center,
            radius = size.maxDimension * 0.62f,
            colors = listOf(Color.Black.copy(alpha = 0.92f), Color.Black.copy(alpha = 0.8f), Color.Black.copy(alpha = 0.18f)),
            colorStops = listOf(0f, 0.45f, 1f)
        )
        return ComposeShader(light, fade, PorterDuff.Mode.DST_IN)
    }
}

/** How far along an album is, in words: "3 of 10 sorted", or "Completed · 10 sorted" once all of it is. */
@Composable
fun albumProgressText(treatedCount: Int, assetCount: Int, nothingToSort: Boolean): String = when {
    nothingToSort -> stringResource(R.string.home_album_nothing_to_sort)
    treatedCount >= assetCount -> pluralStringResource(R.plurals.home_album_completed, treatedCount, treatedCount)
    else -> pluralStringResource(R.plurals.home_album_progress, treatedCount, treatedCount, assetCount)
}

/** Expressive shape for a special collection's icon, shared by list and grid views. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
fun virtualCollectionPolygon(albumId: String): RoundedPolygon = when (albumId) {
    Album.VIRTUAL_ALL_ID -> MaterialShapes.Cookie12Sided
    Album.VIRTUAL_ORPHANS_ID -> MaterialShapes.Slanted
    Album.VIRTUAL_DUPLICATES_ID -> MaterialShapes.Clover4Leaf
    else -> MaterialShapes.Cookie9Sided
}

fun getAvatarColor(colorName: String?): Color {
    return when (colorName?.lowercase()) {
        "primary" -> Color(0xFFadcbfa)
        "pink" -> Color(0xFFE91E63)
        "red" -> Color(0xFFF44336)
        "yellow" -> Color(0xFFFFEB3B)
        "blue" -> Color(0xFF2196F3)
        "green" -> Color(0xFF4CAF50)
        "purple" -> Color(0xFF9C27B0)
        "orange" -> Color(0xFFFF9800)
        "gray", "grey" -> Color(0xFF9E9E9E)
        "amber" -> Color(0xFFFFC107)
        "cyan" -> Color(0xFF00BCD4)
        "indigo" -> Color(0xFF3F51B5)
        "lime" -> Color(0xFFCDDC39)
        "teal" -> Color(0xFF009688)
        else -> Color(0xFF9C27B0)
    }
}
