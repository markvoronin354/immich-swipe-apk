package com.markvoronin.immichswipe.feature.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.markvoronin.immichswipe.R
import com.markvoronin.immichswipe.core.AppLogger
import com.markvoronin.immichswipe.domain.model.ServerVersion
import com.markvoronin.immichswipe.feature.common.AppAlertDialog
import com.markvoronin.immichswipe.feature.common.AppButton
import com.markvoronin.immichswipe.feature.common.AppDropdownMenu
import com.markvoronin.immichswipe.feature.common.AppTextField
import com.markvoronin.immichswipe.feature.common.CascadeClock
import com.markvoronin.immichswipe.feature.common.cascadeIn
import com.markvoronin.immichswipe.feature.settings.components.LogsDialog
import com.markvoronin.immichswipe.ui.theme.hasOwnSurfaces
import com.markvoronin.immichswipe.ui.theme.pageBackground

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AuthScreen(
    viewModel: AuthViewModel,
    onCancel: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val scrollState = rememberScrollState()
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()

    var apiKeyVisible by remember { mutableStateOf(false) }
    var urlDropdownExpanded by remember { mutableStateOf(false) }
    var showLogsDialog by remember { mutableStateOf(false) }

    // Once, not again when the phone is turned.
    var hasCascaded by rememberSaveable { mutableStateOf(false) }
    val cascade = remember { CascadeClock(finished = hasCascaded) }
    LaunchedEffect(cascade) {
        hasCascaded = true
        cascade.play()
    }

    val errorMessage = state.error?.let { error ->
        when (error) {
            AuthError.EmptyFields -> stringResource(R.string.login_error_empty)
            AuthError.Dns -> stringResource(R.string.login_error_dns)
            AuthError.Timeout -> stringResource(R.string.login_error_timeout)
            AuthError.Refused -> stringResource(R.string.login_error_refused)
            AuthError.Auth -> stringResource(R.string.login_error_auth)
            is AuthError.Forbidden -> if (error.missing.isEmpty()) {
                stringResource(R.string.login_error_forbidden)
            } else {
                stringResource(R.string.login_error_forbidden_missing, error.missing.joinToString(", "))
            }
            AuthError.NotFound -> stringResource(R.string.login_error_not_found)
            AuthError.Ssl -> stringResource(R.string.login_error_ssl)
            is AuthError.UnsupportedServer -> stringResource(
                R.string.unsupported_server_message,
                error.version.toString(),
                ServerVersion.MINIMUM.toString()
            )
            AuthError.InvalidHeaders -> stringResource(R.string.login_error_headers)
            is AuthError.Server -> stringResource(R.string.login_error_server, error.code)
            is AuthError.Unknown -> error.message ?: stringResource(R.string.login_error_unknown)
        }
    }
    // Key errors go under the API Key field; everything else is about reaching the server.
    val apiKeyHasError = when (state.error) {
        AuthError.Auth, is AuthError.Forbidden -> true
        AuthError.EmptyFields -> state.baseUrl.isNotBlank()
        else -> false
    }
    val headersHaveError = state.error == AuthError.InvalidHeaders
    val urlHasError = state.error != null && !apiKeyHasError && !headersHaveError

    val versionName = remember {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
        } catch (_: Exception) {
            ""
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .pageBackground()
            .systemBarsPadding()
            .imePadding()
    ) {
        val minScreenHeight = maxHeight

        Column(
            modifier = Modifier
                .fillMaxSize()
                .heightIn(min = minScreenHeight)
                .padding(horizontal = 28.dp, vertical = 12.dp)
                .verticalScroll(scrollState),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            if (onCancel != null) {
                Row(
                    modifier = Modifier
                        .cascadeIn(cascade, 0)
                        .fillMaxWidth()
                        .height(40.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.profile_add_account_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                Spacer(Modifier.height(1.dp))
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    contentAlignment = Alignment.TopCenter,
                    modifier = Modifier.cascadeIn(cascade, 0).height(180.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_launcher_icon_foreground),
                        contentDescription = stringResource(R.string.app_name),
                        modifier = Modifier.size(200.dp),
                        contentScale = ContentScale.Fit
                    )

                    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
                    val textLogoRes = if (isDark) R.drawable.immichswipe_text_colors_dark else R.drawable.immichswipe_text_colors_light

                    Image(
                        painter = painterResource(id = textLogoRes),
                        contentDescription = stringResource(R.string.app_name),
                        modifier = Modifier
                            .padding(top = 135.dp)
                            .height(48.dp),
                        contentScale = ContentScale.Fit
                    )
                }

                val fieldShape = RoundedCornerShape(14.dp)

                // The autofill highlight is drawn as a plain rectangle on top of the field, so it
                // has to be clipped to the field outline. The strip Material reserves above the
                // field for the floating label stays unclipped so the label is not cut off.
                val density = LocalDensity.current
                val labelLineHeight = MaterialTheme.typography.bodySmall.lineHeight
                val outlinedClipShape = remember(density, labelLineHeight) {
                    with(density) {
                        val labelInset = labelLineHeight.toPx() / 2
                        val cornerRadius = CornerRadius(14.dp.toPx())
                        GenericShape { size, _ ->
                            addRect(Rect(0f, 0f, size.width, labelInset))
                            addRoundRect(
                                RoundRect(
                                    Rect(0f, labelInset, size.width, size.height),
                                    cornerRadius
                                )
                            )
                        }
                    }
                }

                // A neumorphic field keeps its label inside.
                val fieldClipShape = if (hasOwnSurfaces()) fieldShape else outlinedClipShape

                Box(modifier = Modifier.cascadeIn(cascade, 1).fillMaxWidth()) {
                    AppTextField(
                        value = state.baseUrl,
                        onValueChange = viewModel::onBaseUrlChange,
                        label = stringResource(R.string.login_url_label),
                        placeholder = stringResource(R.string.login_url_placeholder),
                        trailingIcon = if (state.baseUrl.isNotEmpty()) {
                            {
                                IconButton(onClick = { viewModel.onBaseUrlChange("") }) {
                                    Icon(
                                        imageVector = Icons.Default.Clear,
                                        contentDescription = stringResource(R.string.login_clear_fields)
                                    )
                                }
                            }
                        } else null,
                        errorMessage = if (urlHasError) errorMessage.orEmpty() else null,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Next
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(fieldClipShape)
                            .onFocusChanged { focusState ->
                                if (focusState.isFocused && state.savedServerUrls.isNotEmpty()) {
                                    urlDropdownExpanded = true
                                }
                            }
                            .semantics {
                                contentType = ContentType.Username
                            },
                        singleLine = true,
                        shape = fieldShape
                    )

                    AppDropdownMenu(
                        expanded = urlDropdownExpanded && state.savedServerUrls.isNotEmpty(),
                        onDismissRequest = { urlDropdownExpanded = false },
                        modifier = Modifier.fillMaxWidth(0.85f)
                    ) {
                        state.savedServerUrls.forEach { url ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = url,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.History,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                trailingIcon = {
                                    IconButton(
                                        onClick = { viewModel.removeSavedServerUrl(url) },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = stringResource(R.string.cd_remove),
                                            tint = MaterialTheme.colorScheme.outline,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                },
                                onClick = {
                                    viewModel.onBaseUrlChange(url)
                                    urlDropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                AppTextField(
                    value = state.apiKey,
                    onValueChange = viewModel::onApiKeyChange,
                    label = stringResource(R.string.login_api_key_label),
                    trailingIcon = {
                        IconButton(onClick = { apiKeyVisible = !apiKeyVisible }) {
                            Icon(
                                imageVector = if (apiKeyVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = stringResource(R.string.cd_toggle_key_visibility),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    errorMessage = if (apiKeyHasError) errorMessage.orEmpty() else null,
                    visualTransformation = if (apiKeyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    modifier = Modifier
                        .cascadeIn(cascade, 2)
                        .fillMaxWidth()
                        .clip(fieldClipShape)
                        .semantics {
                            contentType = ContentType.Password
                        },
                    singleLine = true,
                    shape = fieldShape
                )

                var advancedExpanded by remember { mutableStateOf(false) }
                var headerValuesVisible by remember { mutableStateOf(false) }
                val advancedVisible = advancedExpanded || headersHaveError

                TextButton(
                    onClick = { advancedExpanded = !advancedExpanded },
                    modifier = Modifier.align(Alignment.Start).cascadeIn(cascade, 3)
                ) {
                    Text(stringResource(R.string.login_advanced))
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = if (advancedVisible) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }

                AnimatedVisibility(
                    visible = advancedVisible,
                    enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) +
                        fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
                    exit = shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) +
                        fadeOut(MaterialTheme.motionScheme.defaultEffectsSpec())
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.login_headers_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        state.headers.forEachIndexed { index, entry ->
                            AppTextField(
                                value = entry.name,
                                onValueChange = { viewModel.onHeaderChange(index, entry.copy(name = it)) },
                                label = stringResource(R.string.login_header_name),
                                trailingIcon = {
                                    IconButton(onClick = { viewModel.onRemoveHeader(index) }) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = stringResource(R.string.cd_remove_header),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                },
                                // Shown once, below all the headers.
                                errorMessage = if (headersHaveError) errorMessage.orEmpty() else null,
                                showErrorMessage = false,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Ascii,
                                    imeAction = ImeAction.Next
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(fieldClipShape),
                                singleLine = true,
                                shape = fieldShape
                            )
                            AppTextField(
                                value = entry.value,
                                onValueChange = { viewModel.onHeaderChange(index, entry.copy(value = it)) },
                                label = stringResource(R.string.login_header_value),
                                trailingIcon = {
                                    IconButton(onClick = { headerValuesVisible = !headerValuesVisible }) {
                                        Icon(
                                            imageVector = if (headerValuesVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = stringResource(R.string.cd_toggle_key_visibility),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                },
                                // Shown once, below all the headers.
                                errorMessage = if (headersHaveError) errorMessage.orEmpty() else null,
                                showErrorMessage = false,
                                visualTransformation = if (headerValuesVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Next
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(fieldClipShape),
                                singleLine = true,
                                shape = fieldShape
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                        if (headersHaveError) {
                            Text(
                                text = errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        TextButton(
                            onClick = viewModel::onAddHeader,
                            modifier = Modifier.align(Alignment.Start)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.login_add_header))
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))

                var showApiKeyTutorial by remember { mutableStateOf(false) }

                TextButton(
                    onClick = { showApiKeyTutorial = true },
                    modifier = Modifier.align(Alignment.Start).cascadeIn(cascade, 4)
                ) {
                    Text(stringResource(R.string.login_api_key_tutorial_link))
                }

                if (showApiKeyTutorial) {
                    AppAlertDialog(
                        onDismissRequest = { showApiKeyTutorial = false },
                        title = { Text(stringResource(R.string.login_api_key_tutorial_title)) },
                        text = {
                            Column(
                                modifier = Modifier.verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(stringResource(R.string.login_api_key_tutorial_step1))
                                Text(stringResource(R.string.login_api_key_tutorial_step2))
                                Text(stringResource(R.string.login_api_key_tutorial_step3))
                                Text(stringResource(R.string.login_api_key_tutorial_step4))
                                Text(stringResource(R.string.login_api_key_tutorial_step5))
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { showApiKeyTutorial = false }) {
                                Text(stringResource(R.string.tutorial_finish))
                            }
                        }
                    )
                }

                if (state.showInsecureHttpWarning) {
                    AppAlertDialog(
                        onDismissRequest = { viewModel.dismissInsecureHttpWarning() },
                        title = { Text(stringResource(R.string.login_insecure_http_title)) },
                        text = { Text(stringResource(R.string.login_insecure_http_message)) },
                        confirmButton = {
                            TextButton(onClick = { viewModel.login(allowInsecureHttp = true) }) {
                                Text(stringResource(R.string.login_insecure_http_confirm))
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { viewModel.dismissInsecureHttpWarning() }) {
                                Text(stringResource(R.string.common_cancel))
                            }
                        }
                    )
                }

                if (state.outdatedServerVersion != null || state.missingPermissions.isNotEmpty()) {
                    AppAlertDialog(
                        onDismissRequest = { viewModel.dismissServerWarnings() },
                        title = { Text(stringResource(R.string.login_server_warnings_title)) },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                state.outdatedServerVersion?.let { version ->
                                    Text(
                                        stringResource(
                                            R.string.login_old_server_message,
                                            version.toString(),
                                            ServerVersion.ROTATION_EDITS.toString()
                                        )
                                    )
                                }
                                if (state.missingPermissions.isNotEmpty()) {
                                    Text(
                                        stringResource(
                                            R.string.login_missing_permissions_message,
                                            state.missingPermissions.joinToString(", ")
                                        )
                                    )
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { viewModel.continueDespiteWarnings() }) {
                                Text(stringResource(R.string.login_server_warnings_confirm))
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { viewModel.dismissServerWarnings() }) {
                                Text(stringResource(R.string.common_cancel))
                            }
                        }
                    )
                }

                Spacer(Modifier.height(8.dp))

                AppButton(
                    onClick = { viewModel.login() },
                    modifier = Modifier
                        .cascadeIn(cascade, 5)
                        .fillMaxWidth()
                        .height(52.dp),
                    enabled = !state.isLoading,
                    shape = CircleShape,
                    // Disabled only while logging in, so keep the primary colors behind the indicator.
                    disabledContainerColor = MaterialTheme.colorScheme.primary,
                    disabledContentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    if (state.isLoading) {
                        LoadingIndicator(
                            modifier = Modifier.size(30.dp),
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Login,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.login_button),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                if (onCancel != null) {
                    TextButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .cascadeIn(cascade, 6)
                            .fillMaxWidth()
                            .height(44.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.common_back),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                } else {
                    TextButton(
                        onClick = { viewModel.clearAllFields() },
                        enabled = !state.isLoading && (state.baseUrl.isNotEmpty() || state.apiKey.isNotEmpty()),
                        modifier = Modifier
                            .cascadeIn(cascade, 6)
                            .fillMaxWidth()
                            .height(44.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.login_clear_fields),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                if (state.success) {
                    Text(
                        text = stringResource(R.string.login_success),
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Row(
                modifier = Modifier.cascadeIn(cascade, 7).padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = if (versionName.isNotEmpty()) "v$versionName " else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
                TextButton(onClick = { showLogsDialog = true }) {
                    Text(
                        text = stringResource(R.string.login_logs_button),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (showLogsDialog) {
            LogsDialog(
                loadLogs = AppLogger::getLogs,
                context = context,
                clipboard = clipboard,
                scope = scope,
                onClearLogs = { AppLogger.clearLogs() },
                onDismiss = { showLogsDialog = false }
            )
        }
    }
}
