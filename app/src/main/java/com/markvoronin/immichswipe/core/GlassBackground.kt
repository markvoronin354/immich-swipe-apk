package com.markvoronin.immichswipe.core

import androidx.annotation.StringRes
import com.markvoronin.immichswipe.R

/** What is on the page behind the glass in [AppStyle.GLASS]: a drawing in the colors of the palette, or the user's own photo. */
enum class GlassBackground(@StringRes val labelRes: Int) {
    GLOW(R.string.settings_background_glow),
    AURORA(R.string.settings_background_aurora),
    DUNES(R.string.settings_background_dunes),
    BOKEH(R.string.settings_background_bokeh),
    SNOW(R.string.settings_background_snow),
    PHOTO(R.string.settings_background_photo)
}
