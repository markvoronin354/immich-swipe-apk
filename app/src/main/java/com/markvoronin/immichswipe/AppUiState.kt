package com.markvoronin.immichswipe

import com.markvoronin.immichswipe.core.AppPalette
import com.markvoronin.immichswipe.core.AppStyle
import com.markvoronin.immichswipe.core.AppTheme
import com.markvoronin.immichswipe.core.GlassBackground
import com.markvoronin.immichswipe.core.PaletteStyle
import com.markvoronin.immichswipe.domain.model.ServerVersion
import com.markvoronin.immichswipe.ui.theme.GlassPhoto


data class AppUiState(
    val isLoading: Boolean = true,
    val isLoggedIn: Boolean = false,
    val activeUserId: String? = null,
    // The active server's version when it is too old to use safely.
    val unsupportedServer: ServerVersion? = null,
    val themeMode: AppTheme = AppTheme.SYSTEM,
    val palette: AppPalette = AppPalette.WALLPAPER,
    val customPaletteSeed: Int = AppPalette.DEFAULT_CUSTOM_SEED,
    val customPaletteStyle: PaletteStyle = PaletteStyle.BALANCED,
    val appStyle: AppStyle = AppStyle.STANDARD,
    val glassBackground: GlassBackground = GlassBackground.GLOW,
    val glassPhoto: GlassPhoto? = null
)
