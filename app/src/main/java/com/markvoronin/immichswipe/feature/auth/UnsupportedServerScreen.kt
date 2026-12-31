package com.markvoronin.immichswipe.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.markvoronin.immichswipe.R
import com.markvoronin.immichswipe.domain.model.ServerVersion
import com.markvoronin.immichswipe.feature.common.AppAlertDialog
import com.markvoronin.immichswipe.feature.common.AppButton
import com.markvoronin.immichswipe.feature.common.AppOutlinedButton
import com.markvoronin.immichswipe.ui.theme.pageBackground

/** Takes home's place when the server is too old to use safely. Other accounts can still be switched to. */
@Composable
fun UnsupportedServerScreen(
    version: ServerVersion,
    viewModel: UnsupportedServerViewModel,
    modifier: Modifier = Modifier
) {
    val isChecking by viewModel.isChecking.collectAsStateWithLifecycle()
    val otherAccounts by viewModel.otherAccounts.collectAsStateWithLifecycle()
    var showLogoutConfirmation by rememberSaveable { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pageBackground()
            .systemBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(28.dp)
                .widthIn(max = 480.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(48.dp)
            )
            Text(
                text = stringResource(R.string.unsupported_server_title),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center
            )
            Text(
                text = stringResource(
                    R.string.unsupported_server_message,
                    version.toString(),
                    ServerVersion.MINIMUM.toString()
                ),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(bottom = 12.dp)
            )
            AppButton(
                onClick = viewModel::tryAgain,
                enabled = !isChecking,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.unsupported_server_try_again))
            }
            otherAccounts.forEach { account ->
                AppOutlinedButton(
                    onClick = { viewModel.switchAccount(account.userId) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.unsupported_server_switch_account, account.label))
                }
            }
            // As in the account popup: the login screen can't lead back to the other saved accounts.
            if (otherAccounts.isEmpty()) {
                TextButton(
                    onClick = { showLogoutConfirmation = true },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.profile_logout_button))
                }
            }
        }
    }

    if (showLogoutConfirmation) {
        AppAlertDialog(
            onDismissRequest = { showLogoutConfirmation = false },
            title = { Text(stringResource(R.string.profile_logout_confirm_title)) },
            text = { Text(stringResource(R.string.profile_logout_confirm_msg)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLogoutConfirmation = false
                        viewModel.logout()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.profile_logout_button))
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutConfirmation = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }
}
