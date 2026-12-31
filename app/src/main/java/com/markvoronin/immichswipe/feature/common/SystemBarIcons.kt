package com.markvoronin.immichswipe.feature.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.markvoronin.immichswipe.feature.swipe.utils.findActivity

/** In a dialog that covers the screen: the system bar icons stay as they are on the screen behind. */
@Composable
internal fun KeepSystemBarIcons() {
    val dialogView = LocalView.current
    val context = LocalContext.current
    SideEffect {
        val window = (dialogView.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        val screen = context.findActivity()?.window ?: return@SideEffect
        val screenBars = WindowCompat.getInsetsController(screen, screen.decorView)
        val dialogBars = WindowCompat.getInsetsController(window, dialogView)
        dialogBars.isAppearanceLightStatusBars = screenBars.isAppearanceLightStatusBars
        dialogBars.isAppearanceLightNavigationBars = screenBars.isAppearanceLightNavigationBars
    }
}
