package com.markvoronin.immichswipe.core

import androidx.annotation.StringRes
import com.markvoronin.immichswipe.R

/** How surfaces are told apart: by their tone, or by light and shadow on a single tone. */
enum class AppStyle(@StringRes val labelRes: Int) {
    STANDARD(R.string.settings_style_standard),
    NEUMORPHIC(R.string.settings_style_neumorphic)
}
