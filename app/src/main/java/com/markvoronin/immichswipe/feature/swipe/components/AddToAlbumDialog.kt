package com.markvoronin.immichswipe.feature.swipe.components

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LibraryAdd
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import com.markvoronin.immichswipe.R
import com.markvoronin.immichswipe.domain.model.Album
import com.markvoronin.immichswipe.feature.common.AppAlertDialog
import com.markvoronin.immichswipe.feature.common.AppButton
import com.markvoronin.immichswipe.feature.common.AppIconButton
import com.markvoronin.immichswipe.feature.common.AppTextField
import com.markvoronin.immichswipe.feature.common.DialogPanel
import com.markvoronin.immichswipe.feature.common.SolidShapeLoadingIndicator
import com.markvoronin.immichswipe.feature.home.components.virtualCollectionBackground
import com.markvoronin.immichswipe.feature.home.components.virtualCollectionIcon
import com.markvoronin.immichswipe.feature.settings.components.verticalFadingEdges
import com.markvoronin.immichswipe.ui.theme.ReliefDepth
import com.markvoronin.immichswipe.ui.theme.pressed
import com.markvoronin.immichswipe.ui.theme.raised
import com.markvoronin.immichswipe.ui.theme.raisedBackground
import com.markvoronin.immichswipe.ui.theme.reliefBleed
import com.markvoronin.immichswipe.ui.theme.reliefContainerColor
import com.markvoronin.immichswipe.ui.theme.reliefInset
import com.markvoronin.immichswipe.ui.theme.tileGap
import com.markvoronin.immichswipe.ui.theme.tileShape
import java.text.Normalizer

// Gap between album tiles; shows the popup background, like settings tiles.

private fun String.normalizeForSearch(): String {
    val normalized = Normalizer.normalize(this, Normalizer.Form.NFD)
    return Regex("\\p{InCombiningDiacriticalMarks}+").replace(normalized, "").lowercase()
}

private enum class AlbumListContent { LOADING, EMPTY, ALBUMS }

@Composable
fun AddToAlbumDialog(
    albums: List<Album>,
    isLoading: Boolean,
    showLockButton: Boolean = false,
    showArchiveButton: Boolean = true,
    baseUrl: String = "",
    // Albums that already hold the photo are ticked; the caller treats a tap on one as a removal.
    selectedAlbumIds: Set<String> = emptySet(),
    busyAlbumIds: Set<String> = emptySet(),
    isMembershipLoading: Boolean = false,
    onAlbumSelect: (Album) -> Unit,
    onCreateAlbum: ((String) -> Unit)? = null,
    onLockSelect: (() -> Unit)? = null,
    onArchiveSelect: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    var searchQuery by remember { mutableStateOf("") }
    var showCreateDialog by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    val filteredAlbums = remember(albums, searchQuery) {
        val validAlbums = albums.filter { !it.isVirtual }
        val trimmed = searchQuery.trim()
        if (trimmed.isEmpty()) {
            validAlbums
        } else {
            val queryNormalized = trimmed.normalizeForSearch()
            validAlbums.filter { album ->
                album.albumName.normalizeForSearch().contains(queryNormalized)
            }
        }
    }

    val lockFolderTitle = stringResource(R.string.add_to_album_lock_folder)
    val showLockInDialog = !showLockButton && onLockSelect != null && remember(searchQuery, lockFolderTitle) {
        val trimmed = searchQuery.trim()
        if (trimmed.isEmpty()) {
            true
        } else {
            val q = trimmed.normalizeForSearch()
            lockFolderTitle.normalizeForSearch().contains(q) ||
                    "lock".contains(q) ||
                    "verrouil".contains(q) ||
                    "bloque".contains(q)
        }
    }

    val archiveTitle = stringResource(R.string.swipe_archive)
    val showArchiveInDialog = !showArchiveButton && onArchiveSelect != null && remember(searchQuery, archiveTitle) {
        val trimmed = searchQuery.trim()
        if (trimmed.isEmpty()) {
            true
        } else {
            val q = trimmed.normalizeForSearch()
            archiveTitle.normalizeForSearch().contains(q) || "archive".contains(q)
        }
    }

    val showCreateInDialog = onCreateAlbum != null

    if (showCreateDialog && onCreateAlbum != null) {
        NewAlbumNameDialog(
            initialName = searchQuery.trim(),
            onConfirm = { name ->
                // The picker stays open, so close the name dialog and clear the search to show the new album.
                showCreateDialog = false
                searchQuery = ""
                onCreateAlbum(name)
            },
            onDismiss = { showCreateDialog = false }
        )
    }

    val baseUrlClean = baseUrl.removeSuffix("/")

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .height(580.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            DialogPanel(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(20.dp)
            ) {
                // Header: Close button on left + Centered Title
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppIconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.common_close),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.LibraryAdd,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.add_to_album_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                    }
                    Spacer(modifier = Modifier.size(44.dp))
                }

                Spacer(Modifier.height(16.dp))

                val searchShape = CircleShape

                // Filled pill search field, same as the home screen search bar
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressed(searchShape, ReliefDepth.MEDIUM)
                        .clip(searchShape)
                        .height(52.dp),
                    placeholder = {
                        Text(
                            text = stringResource(R.string.add_to_album_search_placeholder),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.outline
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = searchShape,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = reliefContainerColor(MaterialTheme.colorScheme.surfaceContainerHigh),
                        unfocusedContainerColor = reliefContainerColor(MaterialTheme.colorScheme.surfaceContainerHigh),
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent
                    ),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    )
                )

                Spacer(Modifier.height(16.dp))

                // Album List or Loading / Empty State
                val listContent = when {
                    isLoading -> AlbumListContent.LOADING
                    filteredAlbums.isEmpty() && !showLockInDialog && !showArchiveInDialog && !showCreateInDialog -> AlbumListContent.EMPTY
                    else -> AlbumListContent.ALBUMS
                }
                Crossfade(
                    targetState = listContent,
                    animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
                    label = "AlbumListContent",
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        // Here rather than on the list, whose shadows the fade would cut off otherwise.
                        .reliefBleed()
                ) { content ->
                    when (content) {
                        AlbumListContent.LOADING -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                SolidShapeLoadingIndicator(size = 48.dp)
                            }
                        }
                        AlbumListContent.EMPTY -> {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PhotoLibrary,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                    modifier = Modifier.size(40.dp)
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = stringResource(R.string.add_to_album_no_albums),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }
                        }
                        AlbumListContent.ALBUMS -> {
                            val listState = rememberLazyListState()
                            LazyColumn(
                                state = listState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalFadingEdges(listState, length = 24.dp),
                                contentPadding = PaddingValues(horizontal = reliefInset(), vertical = reliefInset() / 2),
                                verticalArrangement = Arrangement.spacedBy(tileGap())
                            ) {
                                if (showArchiveInDialog || showLockInDialog || showCreateInDialog) {
                                    item(key = "shortcut_items") {
                                        // Archiving and locking stay separate rows: they are different actions.
                                        val newAlbumTitle = stringResource(R.string.add_to_album_new_title)
                                        val shortcuts = buildList {
                                            if (showArchiveInDialog) add(ShortcutAction(Icons.Default.Archive, archiveTitle, onArchiveSelect))
                                            if (showLockInDialog) add(ShortcutAction(Icons.Default.Lock, lockFolderTitle, onLockSelect))
                                            if (showCreateInDialog) add(ShortcutAction(Icons.Default.Add, newAlbumTitle) { showCreateDialog = true })
                                        }
                                        // Gap-joined like the album tiles below: large corners only at the ends.
                                        Column(verticalArrangement = Arrangement.spacedBy(tileGap())) {
                                            shortcuts.forEachIndexed { index, shortcut ->
                                                val top = if (index == 0) 28.dp else 0.dp
                                                val bottom = if (index == shortcuts.lastIndex) 28.dp else 0.dp
                                                ShortcutSelectionItem(
                                                    icon = shortcut.icon,
                                                    title = shortcut.title,
                                                    shape = RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom),
                                                    onClick = shortcut.onClick
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(8.dp))
                                    }
                                }

                                // Albums are gap-joined tiles: large corners only at the ends of the list.
                                itemsIndexed(
                                    items = filteredAlbums,
                                    key = { _, album -> album.id }
                                ) { index, album ->
                                    val top = if (index == 0) 28.dp else 0.dp
                                    val bottom = if (index == filteredAlbums.lastIndex) 28.dp else 0.dp
                                    AlbumSelectionItem(
                                        album = album,
                                        baseUrl = baseUrlClean,
                                        shape = RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom),
                                        selected = album.id in selectedAlbumIds,
                                        busy = album.id in busyAlbumIds,
                                        enabled = !isMembershipLoading && album.id !in busyAlbumIds
                                    ) {
                                        onAlbumSelect(album)
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Tapping an album no longer closes the dialog, so several can be changed before finishing here.
                AppButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.add_to_album_done))
                }
            }
        }
    }
}
}

@Composable
private fun AlbumSelectionItem(
    album: Album,
    baseUrl: String?,
    shape: Shape,
    selected: Boolean,
    busy: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val context = LocalContext.current

    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .raised(tileShape(shape), ReliefDepth.MEDIUM, sunken = { if (selected) 1f else 0f }),
        shape = tileShape(shape),
        color = reliefContainerColor(
            if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
            else MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Cover Thumbnail
            val isVirtual = album.isVirtual

            Surface(
                modifier = Modifier.size(52.dp),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                if (!isVirtual && (album.albumThumbnailAssetId != null) && (baseUrl != null)) {
                    val imageUrl = "$baseUrl/api/assets/${album.albumThumbnailAssetId}/thumbnail?format=WEBP&size=thumbnail"
                    val imageRequest = remember(album.albumThumbnailAssetId, baseUrl) {
                        ImageRequest.Builder(context)
                            .data(imageUrl)
                            .crossfade(enable = true)
                            .precision(Precision.INEXACT)
                            .memoryCachePolicy(CachePolicy.ENABLED)
                            .diskCachePolicy(CachePolicy.ENABLED)
                            .build()
                    }

                    AsyncImage(
                        model = imageRequest,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        placeholder = rememberVectorPainter(Icons.Default.PhotoLibrary),
                        error = rememberVectorPainter(Icons.Default.PhotoLibrary)
                    )
                } else {
                    Box(
                        modifier = Modifier.fillMaxSize().virtualCollectionBackground(album.id, isInGrid = true),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = virtualCollectionIcon(album.id),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = album.albumName,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.add_to_album_items_count, album.assetCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }

            when {
                busy -> SolidShapeLoadingIndicator(
                    modifier = Modifier.padding(start = 8.dp),
                    size = 24.dp
                )
                selected -> Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = stringResource(R.string.add_to_album_already_in),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 8.dp)
                )
                else -> Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun NewAlbumNameDialog(
    initialName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    // Creating is a network call: lock the dialog after the first tap so it can't create two albums.
    var submitted by remember { mutableStateOf(false) }
    val trimmed = name.trim()
    val canCreate = trimmed.isNotEmpty() && !submitted
    val create = {
        submitted = true
        onConfirm(trimmed)
    }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    AppAlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .raisedBackground(MaterialTheme.colorScheme.primaryContainer, MaterialShapes.Cookie9Sided.toShape()),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        },
        title = {
            Text(
                text = stringResource(R.string.add_to_album_new_title),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            AppTextField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
                label = stringResource(R.string.add_to_album_new_name_label),
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { if (canCreate) create() })
            )
        },
        confirmButton = {
            TextButton(onClick = { create() }, enabled = canCreate) {
                Text(stringResource(R.string.add_to_album_new_create))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        }
    )
}

private class ShortcutAction(val icon: ImageVector, val title: String, val onClick: () -> Unit)

@Composable
private fun ShortcutSelectionItem(
    icon: ImageVector,
    title: String,
    shape: Shape,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .raised(tileShape(shape), ReliefDepth.MEDIUM),
        shape = tileShape(shape),
        color = reliefContainerColor(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(36.dp).raised(RoundedCornerShape(10.dp), ReliefDepth.LOW),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primary
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(Modifier.width(14.dp))

            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )

            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 8.dp)
            )
        }
    }
}

