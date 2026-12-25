package com.markvoronin.immichswipe.feature.common

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.markvoronin.immichswipe.ui.theme.ReliefDepth
import com.markvoronin.immichswipe.ui.theme.castShadow
import com.markvoronin.immichswipe.ui.theme.isNeumorphic

/** The panel of a dialog that is laid out by hand. */
@Composable
internal fun DialogPanel(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    Surface(
        modifier = modifier.castShadow(shape, ReliefDepth.HIGH),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shadowElevation = if (isNeumorphic()) 0.dp else 10.dp,
        content = content
    )
}
