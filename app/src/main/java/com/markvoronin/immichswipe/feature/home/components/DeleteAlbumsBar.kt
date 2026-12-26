package com.markvoronin.immichswipe.feature.home.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.markvoronin.immichswipe.R
import com.markvoronin.immichswipe.domain.model.Album
import com.markvoronin.immichswipe.feature.common.AppAlertDialog
import com.markvoronin.immichswipe.feature.common.AppButton
import com.markvoronin.immichswipe.feature.home.AlbumDeletion
import com.markvoronin.immichswipe.ui.theme.errorFill
import com.markvoronin.immichswipe.ui.theme.raisedBackground

/** The button under the album list that deletes the selected albums. It takes the place of [SyncAllBar]. */
@Composable
fun DeleteAlbumsBar(count: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    AppButton(
        onClick = onClick,
        containerColor = errorFill(),
        contentColor = MaterialTheme.colorScheme.onError,
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(pluralStringResource(R.plurals.home_delete_albums_button, count, count))
    }
}

/** Asks before deleting [albums], and stays open to show what went wrong. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DeleteAlbumsDialog(
    albums: List<Album>,
    userId: String?,
    deletion: AlbumDeletion,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AppAlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            // Same gem shape and error color as the other destructive dialogs.
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .raisedBackground(errorFill(), MaterialShapes.Gem.toShape()),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onError
                )
            }
        },
        title = {
            Text(
                text = pluralStringResource(R.plurals.home_delete_albums_title, albums.size, albums.size),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Named in full: a search or a collapsed section can hide a selected album from the list.
                Column(Modifier.heightIn(max = 160.dp).verticalScroll(rememberScrollState())) {
                    albums.forEach { album ->
                        Text(
                            text = album.albumName,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (deletion.failed) {
                    Text(
                        text = deletion.missingPermission
                            ?.let { stringResource(R.string.home_delete_albums_permission_error, it) }
                            ?: stringResource(R.string.home_delete_albums_error),
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    Text(stringResource(R.string.home_delete_albums_msg))
                    if (userId != null && albums.any { it.isSharedByUser(userId) }) {
                        Text(
                            text = stringResource(R.string.home_delete_albums_shared),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                if (deletion.isRunning) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            // Trying again can't help while the API key lacks the permission.
            if (deletion.missingPermission == null) {
                TextButton(onClick = onConfirm, enabled = !deletion.isRunning) {
                    Text(
                        text = stringResource(
                            when {
                                deletion.isRunning -> R.string.home_deleting_albums
                                deletion.failed -> R.string.home_retry_button
                                else -> R.string.common_delete
                            }
                        ),
                        color = if (deletion.isRunning) Color.Unspecified else MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !deletion.isRunning) {
                Text(stringResource(if (deletion.failed) R.string.common_close else R.string.common_cancel))
            }
        }
    )
}
