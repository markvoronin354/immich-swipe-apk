package com.markvoronin.immichswipe.feature.home.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.markvoronin.immichswipe.domain.model.Album

/** How an album is shown while albums are being selected. */
enum class AlbumSelectState {
    /** Nothing is being selected. */
    NONE,
    SELECTED,
    UNSELECTED,

    /** Can't be selected: a smart collection, or someone else's album. */
    UNAVAILABLE
}

/** The albums selected in the list or grid. A long press starts selecting; after that, a tap is enough. */
class AlbumSelection(
    private val selectedIds: Set<String>,
    private val canSelect: (Album) -> Boolean,
    val onToggle: (Album) -> Unit
) {
    val isActive: Boolean get() = selectedIds.isNotEmpty()

    fun stateOf(album: Album): AlbumSelectState = when {
        !isActive -> AlbumSelectState.NONE
        album.id in selectedIds -> AlbumSelectState.SELECTED
        canSelect(album) -> AlbumSelectState.UNSELECTED
        else -> AlbumSelectState.UNAVAILABLE
    }
}

/** How much an album that can't be selected fades. */
internal const val UnavailableAlbumAlpha = 0.4f

@Composable
internal fun AlbumSelectMark(
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    uncheckedColor: Color = MaterialTheme.colorScheme.outline
) {
    Icon(
        imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
        // The row or tile itself says whether it is selected.
        contentDescription = null,
        tint = if (isSelected) MaterialTheme.colorScheme.primary else uncheckedColor,
        modifier = modifier
    )
}
