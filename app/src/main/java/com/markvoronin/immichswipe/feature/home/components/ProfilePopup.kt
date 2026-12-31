package com.markvoronin.immichswipe.feature.home.components

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.net.toUri
import com.markvoronin.immichswipe.BuildConfig
import com.markvoronin.immichswipe.R
import com.markvoronin.immichswipe.core.ConnectionLevel
import com.markvoronin.immichswipe.core.ConnectionStatus
import com.markvoronin.immichswipe.domain.model.AccountSummary
import com.markvoronin.immichswipe.domain.model.User
import com.markvoronin.immichswipe.feature.common.AppAlertDialog
import com.markvoronin.immichswipe.feature.common.AppButton
import com.markvoronin.immichswipe.feature.common.AppIconButton
import com.markvoronin.immichswipe.feature.common.COOKIE_TURN_MILLIS
import com.markvoronin.immichswipe.feature.common.KeepSystemBarIcons
import com.markvoronin.immichswipe.feature.common.ReliefProgressBar
import com.markvoronin.immichswipe.feature.common.cascadeIn
import com.markvoronin.immichswipe.feature.common.rememberCascadeProgress
import com.markvoronin.immichswipe.feature.settings.components.SettingsItemGap
import com.markvoronin.immichswipe.feature.settings.components.verticalFadingEdges
import com.markvoronin.immichswipe.feature.swipe.utils.formatSize
import com.markvoronin.immichswipe.ui.theme.asText
import com.markvoronin.immichswipe.ui.theme.dialogPane
import com.markvoronin.immichswipe.ui.theme.errorFill
import com.markvoronin.immichswipe.ui.theme.hasOwnSurfaces
import com.markvoronin.immichswipe.ui.theme.isGlass
import com.markvoronin.immichswipe.ui.theme.raised
import com.markvoronin.immichswipe.ui.theme.raisedBackground
import com.markvoronin.immichswipe.ui.theme.reliefContainerColor

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ProfilePopup(
    user: User?,
    savedAccounts: List<AccountSummary>,
    connectionStatus: ConnectionStatus,
    baseUrl: String = "",
    onClose: () -> Unit,
    onSettingsClick: () -> Unit,
    onSwitchAccount: (String) -> Unit,
    onRemoveAccount: (String) -> Unit,
    onAddAccount: () -> Unit,
    onLogout: () -> Unit,
    onWhatsNewClick: () -> Unit,
    toSettings: PopupToSettings = remember { PopupToSettings() }
) {
    val context = LocalContext.current
    val baseUrlClean = baseUrl.removeSuffix("/")

    var showLogoutConfirmation by remember { mutableStateOf(false) }
    var accountToRemove by remember { mutableStateOf<AccountSummary?>(null) }
    // Popup background; tile gaps use it so tiles look separated.
    val popupColor = MaterialTheme.colorScheme.surfaceContainerLow

    val pageColor = MaterialTheme.colorScheme.background
    val isGlass = isGlass()
    val currentOnClose by rememberUpdatedState(onClose)

    Dialog(
        onDismissRequest = { if (!toSettings.isRunning) onClose() },
        // The window covers the screen, so the popup can grow into the settings.
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        KeepSystemBarIcons()
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        LaunchedEffect(window, toSettings.isRunning, toSettings.isCovering) {
            if (window == null || !toSettings.isRunning) return@LaunchedEffect
            if (isGlass) {
                val dimAmount = window.attributes.dimAmount
                snapshotFlow { toSettings.progress }.collect { window.setDimAmount(dimAmount * (1f - it)) }
            } else if (toSettings.isCovering) {
                // Unseen behind the panel.
                window.setDimAmount(0f)
            }
        }

        with(toSettings) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (isGlass) Modifier else Modifier.growingPanel(popupColor, pageColor, corner = 28.dp)),
            contentAlignment = Alignment.Center
        ) {
        Box(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { currentOnClose() } })
        Surface(
            modifier = Modifier
                .safeDrawingPadding()
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.85f)
                .padding(vertical = 16.dp)
                .onGloballyPositioned { popupBounds = Rect(it.positionInRoot(), it.size.toSize()) }
                .leavingPopup(isGlass)
                .dialogPane(RoundedCornerShape(28.dp), isOpen = !isRunning),
            shape = RoundedCornerShape(28.dp),
            color = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header with logo and close button (static)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppIconButton(onClick = onClose) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.common_close), modifier = Modifier.size(28.dp))
                    }
                    Text(
                        text = stringResource(R.string.profile_account_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    AppIconButton(onClick = onSettingsClick) {
                        Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.settings_title), modifier = Modifier.size(28.dp))
                    }
                }

                val scrollState = rememberScrollState()

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalFadingEdges(scrollState, length = 32.dp)
                        .padding(horizontal = 24.dp)
                        .verticalScroll(scrollState),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(Modifier.height(12.dp))

                CascadingAvatar(user = user, baseUrl = baseUrlClean)

                Spacer(Modifier.height(16.dp))

                Text(
                    text = user?.name ?: stringResource(R.string.home_user_fallback),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.cascadeIn(1)
                )
                Text(
                    text = user?.email ?: "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.cascadeIn(1)
                )

                Spacer(Modifier.height(20.dp))

                // Account details: storage and server status as gap-separated tiles
                Surface(
                    modifier = Modifier.fillMaxWidth().cascadeIn(2).raised(RoundedCornerShape(28.dp)),
                    shape = RoundedCornerShape(28.dp),
                    color = reliefContainerColor(MaterialTheme.colorScheme.surfaceContainerHigh)
                ) {
                Column {
                val quotaUsage = user?.quotaUsageInBytes
                if (quotaUsage != null) {
                    val quotaSize = user.quotaSizeInBytes
                    val usageStr = formatSize(quotaUsage)
                    val quotaStr = if (quotaSize != null && quotaSize > 0L) {
                        formatSize(quotaSize)
                    } else {
                        stringResource(R.string.profile_storage_unlimited)
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        // Label above the value: side by side they collide in the narrow popup.
                        Text(
                            text = stringResource(R.string.profile_storage_usage),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                        Text(
                            text = "$usageStr / $quotaStr",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        if (quotaSize != null && quotaSize > 0L) {
                            Spacer(Modifier.height(8.dp))
                            val progress = (quotaUsage.toFloat() / quotaSize.toFloat()).coerceIn(0f, 1f)
                            val barColor = MaterialTheme.colorScheme.primary
                            val trackColor = barColor.copy(alpha = 0.2f)

                            if (hasOwnSurfaces()) {
                                ReliefProgressBar(progress = progress, color = barColor, modifier = Modifier.fillMaxWidth(), height = 12.dp)
                            } else Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                            ) {
                                val barHeight = 6.dp.toPx()
                                val dotRadius = 3.dp.toPx()
                                val yCenter = size.height / 2f
                                val endX = size.width - dotRadius
                                val trackWidth = endX - dotRadius

                                drawLine(
                                    color = trackColor,
                                    start = Offset(dotRadius, yCenter),
                                    end = Offset(endX, yCenter),
                                    strokeWidth = barHeight,
                                    cap = StrokeCap.Round
                                )

                                val progressX = dotRadius + trackWidth * progress
                                if (progress > 0f) {
                                    drawLine(
                                        color = barColor,
                                        start = Offset(dotRadius, yCenter),
                                        end = Offset(progressX, yCenter),
                                        strokeWidth = barHeight,
                                        cap = StrokeCap.Round
                                    )
                                }

                                drawCircle(
                                    color = barColor,
                                    radius = dotRadius,
                                    center = Offset(dotRadius, yCenter)
                                )

                                drawCircle(
                                    color = barColor,
                                    radius = dotRadius,
                                    center = Offset(endX, yCenter)
                                )
                            }
                        }
                    }
                    SettingsItemGap(color = popupColor)
                }

                    // Server status
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(connectionStatus.level.color, CircleShape)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = when(connectionStatus.level) {
                                ConnectionLevel.ONLINE -> stringResource(R.string.diag_online)
                                ConnectionLevel.ISSUES -> stringResource(R.string.diag_issues)
                                ConnectionLevel.OFFLINE -> stringResource(R.string.diag_offline)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = connectionStatus.level.color.asText()
                        )
                    }
                }
                }

                Spacer(Modifier.height(16.dp))

                // Saved Accounts Section Header (SettingsSection style)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .cascadeIn(3)
                        .padding(horizontal = 4.dp, vertical = 6.dp)
                ) {
                    Icon(
                        Icons.Default.People,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.profile_saved_accounts),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                // Saved Accounts Card Container
                Surface(
                    modifier = Modifier.fillMaxWidth().cascadeIn(4).raised(RoundedCornerShape(28.dp)),
                    shape = RoundedCornerShape(28.dp),
                    color = reliefContainerColor(MaterialTheme.colorScheme.surfaceContainerHigh)
                ) {
                    Column {
                        savedAccounts.forEach { account ->
                            val isCurrent = account.userId == user?.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { if (!isCurrent) onSwitchAccount(account.userId) }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(contentAlignment = Alignment.BottomEnd) {
                                    UserAvatar(
                                        userId = account.userId,
                                        baseUrl = account.baseUrl,
                                        loadAsAccountId = account.userId,
                                        name = account.userName ?: account.userEmail,
                                        avatarColorName = account.avatarColor,
                                        modifier = Modifier.size(32.dp),
                                        borderWidth = 1.dp,
                                        contentDescription = account.userName
                                    )
                                    if (isCurrent) {
                                        Surface(
                                            modifier = Modifier.size(12.dp),
                                            color = MaterialTheme.colorScheme.primary,
                                            shape = CircleShape,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceContainerHigh)
                                        ) {
                                            Icon(Icons.Default.Check, null, modifier = Modifier.padding(1.dp), tint = Color.White)
                                        }
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = account.userName ?: stringResource(R.string.home_user_fallback),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = account.userEmail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.outline,
                                        maxLines = 1
                                    )
                                }
                                
                                if (!isCurrent) {
                                    IconButton(
                                        onClick = { accountToRemove = account },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = stringResource(R.string.cd_remove),
                                            tint = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                            SettingsItemGap(color = popupColor)
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onAddAccount() }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.PersonAdd, 
                                null, 
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.profile_add_account),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                if (savedAccounts.size <= 1) {
                    Spacer(Modifier.height(20.dp))

                    // Logout Action Button (Settings style)
                    AppButton(
                        onClick = { showLogoutConfirmation = true },
                        modifier = Modifier.fillMaxWidth().height(44.dp).cascadeIn(5),
                        containerColor = errorFill(),
                        contentColor = MaterialTheme.colorScheme.onError
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(R.string.profile_logout_button),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                // Source Code Link
                Row(
                    modifier = Modifier
                        .cascadeIn(6)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            val intent = Intent(
                                Intent.ACTION_VIEW,
                                "https://github.com/markvoronin354/immich-swipe-apk".toUri()
                            )
                            context.startActivity(intent)
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = rememberVectorPainter(Icons.Default.Code),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.profile_source_code),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Application version, which leads to what is new in it
                Text(
                    text = "v${BuildConfig.VERSION_NAME} · ${stringResource(R.string.whats_new_title)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .cascadeIn(7)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onWhatsNewClick)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                )
                Spacer(Modifier.height(16.dp))
            }
        }
    }
        // Nothing in the popup can be tapped anymore once it leaves.
        if (isRunning) Box(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { } })
        }
        }
    }



    if (showLogoutConfirmation) {
        AppAlertDialog(
            onDismissRequest = { showLogoutConfirmation = false },
            icon = {
                // Same gem shape and error color as the destructive settings dialogs.
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .raisedBackground(errorFill(), MaterialShapes.Gem.toShape()),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Logout,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onError
                    )
                }
            },
            title = {
                Text(
                    text = stringResource(R.string.profile_logout_confirm_title),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            text = {
                Text(stringResource(R.string.profile_logout_confirm_msg))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLogoutConfirmation = false
                        onLogout()
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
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

    if (accountToRemove != null) {
        val targetAccount = accountToRemove!!
        val targetName = targetAccount.userName?.ifBlank { null } ?: targetAccount.userEmail
        AppAlertDialog(
            onDismissRequest = { accountToRemove = null },
            icon = {
                // Same gem shape and error color as the destructive settings dialogs.
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .raisedBackground(errorFill(), MaterialShapes.Gem.toShape()),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onError
                    )
                }
            },
            title = {
                Text(
                    text = stringResource(R.string.profile_remove_account_confirm_title),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            text = {
                Text(stringResource(R.string.profile_remove_account_confirm_msg, targetName))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val userId = targetAccount.userId
                        accountToRemove = null
                        onRemoveAccount(userId)
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text(stringResource(R.string.common_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { accountToRemove = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }
}

/** Grows into place at the head of the cascade, while its cookie outline turns to a stop around the photo. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CascadingAvatar(user: User?, baseUrl: String) {
    val progress = rememberCascadeProgress(index = 0, durationMillis = COOKIE_TURN_MILLIS)
    val shape = MaterialShapes.Cookie9Sided.toShape()
    Box(
        modifier = Modifier
            .graphicsLayer {
                val scale = 0.6f + 0.4f * progress.value
                scaleX = scale
                scaleY = scale
            }
            // Its light comes from the top left, so it can't turn along: it fades in once the outline is nearly still.
            .raised(shape, alpha = { ((progress.value - 0.9f) / 0.1f).coerceIn(0f, 1f) })
            .padding(if (hasOwnSurfaces()) 6.dp else 0.dp)
            .graphicsLayer { alpha = progress.value }
    ) {
        UserAvatar(
            userId = user?.id,
            baseUrl = baseUrl,
            name = user?.name ?: user?.email,
            avatarColorName = user?.avatarColor,
            modifier = Modifier.size(96.dp),
            borderWidth = 3.dp,
            shape = shape,
            outlineTurn = { (progress.value - 1f) * 90f },
            contentDescription = stringResource(R.string.settings_section_account)
        )
    }
}
