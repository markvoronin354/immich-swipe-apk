package com.markvoronin.immichswipe.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

val Blue80 = Color(0xFFA8C7FA)
val BlueGrey80 = Color(0xFFBCC7DB)
val LightBlue80 = Color(0xFFD6BEE4)

val Blue40 = Color(0xff24558e)
val BlueGrey40 = Color(0xFF535F70)
val LightBlue40 = Color(0xFF6B5778)

val VirtualGold = Color(0xFFAF9A56)

/** [VirtualGold], with more contrast on the neumorphic style's darker light surfaces. */
@Composable
@ReadOnlyComposable
fun virtualGold(): Color = when {
    !isNeumorphic() -> VirtualGold
    MaterialTheme.colorScheme.background.luminance() > 0.5f -> VirtualGold.withTone(43f)
    else -> VirtualGold.withTone(77f)
}
