package com.markvoronin.immichswipe.feature.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.SubcomposeAsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.markvoronin.immichswipe.core.util.asAccount

@Composable
fun UserAvatar(
    userId: String?,
    baseUrl: String,
    name: String?,
    avatarColorName: String?,
    modifier: Modifier = Modifier,
    // Set for avatars of saved accounts other than the active one, so they load with their own key.
    loadAsAccountId: String? = null,
    borderWidth: Dp = 1.dp,
    shape: Shape = CircleShape,
    // Turns the outline by this many degrees, while the photo inside stays upright.
    outlineTurn: () -> Float = { 0f },
    contentDescription: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val avatarColor = getAvatarColor(avatarColorName)
    val baseUrlClean = baseUrl.removeSuffix("/")
    val imageUrl = if (!userId.isNullOrEmpty() && baseUrlClean.isNotEmpty()) {
        "$baseUrlClean/api/users/$userId/profile-image"
    } else {
        null
    }

    val baseModifier = modifier
        .graphicsLayer { rotationZ = outlineTurn() }
        .border(borderWidth, avatarColor, shape)
        .padding(borderWidth)
        .clip(shape)
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }
        // On the avatar itself, so it also covers the letter placeholder shown while the image loads or is missing.
        .let { if (contentDescription != null) it.semantics { this.contentDescription = contentDescription } else it }
        .graphicsLayer { rotationZ = -outlineTurn() }

    if (imageUrl != null) {
        SubcomposeAsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(imageUrl)
                .let { builder -> if (loadAsAccountId != null) builder.asAccount(loadAsAccountId) else builder }
                .crossfade(enable = true)
                .build(),
            contentDescription = null,
            modifier = baseModifier,
            contentScale = ContentScale.Crop,
            loading = {
                AvatarPlaceholder(
                    name = name,
                    avatarColor = avatarColor,
                )
            },
            error = {
                AvatarPlaceholder(
                    name = name,
                    avatarColor = avatarColor,
                )
            },
        )
    } else {
        Box(modifier = baseModifier) {
            AvatarPlaceholder(
                name = name,
                avatarColor = avatarColor,
            )
        }
    }
}

@Composable
fun AvatarPlaceholder(
    name: String?,
    avatarColor: Color,
    modifier: Modifier = Modifier,
) {
    val initial = name?.trim()?.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()
    val isLightColor = avatarColor.luminance() > 0.6f
    val contentColor = if (isLightColor) Color.Black.copy(alpha = 0.87f) else Color.White

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            // The avatar clips it to its own shape.
            .background(avatarColor),
        contentAlignment = Alignment.Center,
    ) {
        val minDim = minOf(maxWidth, maxHeight)
        if (minDim > 0.dp) {
            val fontSize = (minDim.value * 0.45f).sp
            val iconSize = minDim * 0.55f

            if (initial != null) {
                Text(
                    text = initial.toString(),
                    color = contentColor,
                    fontSize = fontSize,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(iconSize),
                )
            }
        }
    }
}
