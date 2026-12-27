package com.markvoronin.immichswipe.feature.home.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.markvoronin.immichswipe.R
import com.markvoronin.immichswipe.feature.common.AppAlertDialog
import com.markvoronin.immichswipe.feature.common.AppButton
import com.markvoronin.immichswipe.feature.home.PendingChanges
import com.markvoronin.immichswipe.feature.home.SyncAllError
import com.markvoronin.immichswipe.feature.home.SyncAllUiState
import com.markvoronin.immichswipe.feature.home.SyncAllViewModel

/** The "Sync all" button under the album list, with its confirmation. Empty when everything is synced. */
@Composable
fun SyncAllBar(
    sessionKey: String,
    onSynced: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SyncAllViewModel = hiltViewModel(key = "sync-all-$sessionKey")
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val localDeleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.onLocalDeleteResult(confirmed = result.resultCode == android.app.Activity.RESULT_OK)
    }
    LaunchedEffect(state.localDeleteIntent) {
        state.localDeleteIntent?.let {
            localDeleteLauncher.launch(IntentSenderRequest.Builder(it).build())
        }
    }

    if (state.unsyncedCount > 0) {
        AppButton(
            onClick = viewModel::requestSync,
            modifier = modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(pluralStringResource(R.plurals.home_sync_all_button, state.unsyncedCount, state.unsyncedCount))
        }
    }

    state.pending?.let { pending ->
        SyncAllDialog(
            state = state,
            pending = pending,
            onConfirm = { viewModel.sync(onSynced) },
            onDismiss = viewModel::dismiss
        )
    }
}

@Composable
private fun SyncAllDialog(
    state: SyncAllUiState,
    pending: PendingChanges,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.home_sync_all_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val error = state.error
                if (error != null) {
                    val message = if (error == SyncAllError.PERMISSION_DENIED) {
                        R.string.swipe_sync_permission_denied
                    } else {
                        R.string.swipe_sync_partial_failure
                    }
                    Text(stringResource(message), color = MaterialTheme.colorScheme.error)
                } else {
                    listOf(
                        R.string.swipe_delete to pending.delete,
                        R.string.swipe_archive to pending.archive,
                        R.string.swipe_locked to pending.lock,
                        R.string.swipe_keep to pending.keep,
                        R.string.swipe_favorite to pending.favorite
                    ).filter { it.second > 0 }.forEach { (label, count) ->
                        Text(stringResource(R.string.home_sync_all_line, stringResource(label), count))
                    }
                    if (pending.delete > 0) {
                        Text(
                            stringResource(R.string.home_sync_all_delete_warning),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                if (state.isSyncing) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            if (state.error == null) {
                TextButton(onClick = onConfirm, enabled = !state.isSyncing) {
                    Text(
                        stringResource(
                            if (state.isSyncing) R.string.swipe_syncing else R.string.swipe_sync_changes
                        )
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !state.isSyncing) {
                Text(stringResource(if (state.error == null) R.string.common_cancel else R.string.common_close))
            }
        }
    )
}
