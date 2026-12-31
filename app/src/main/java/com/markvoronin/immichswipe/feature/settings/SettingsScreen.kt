package com.markvoronin.immichswipe.feature.settings

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AdsClick
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CalendarViewWeek
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PhonelinkErase
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.SettingsSuggest
import androidx.compose.material.icons.filled.SwipeLeft
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.VolunteerActivism
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.markvoronin.immichswipe.R
import com.markvoronin.immichswipe.core.AppStyle
import com.markvoronin.immichswipe.core.AppTheme
import com.markvoronin.immichswipe.core.PlaybackBehavior
import com.markvoronin.immichswipe.core.ReminderInterval
import com.markvoronin.immichswipe.feature.common.AppAlertDialog
import com.markvoronin.immichswipe.feature.common.AppButton
import com.markvoronin.immichswipe.feature.common.AppTopBar
import com.markvoronin.immichswipe.feature.common.AppTopBarTitle
import com.markvoronin.immichswipe.feature.home.components.UserAvatar
import com.markvoronin.immichswipe.feature.settings.components.ActionButtonsScreen
import com.markvoronin.immichswipe.feature.settings.components.ClearCacheDialog
import com.markvoronin.immichswipe.feature.settings.components.CustomReminderDialog
import com.markvoronin.immichswipe.feature.settings.components.GlassBackgroundSelector
import com.markvoronin.immichswipe.feature.settings.components.DatabaseActionDialog
import com.markvoronin.immichswipe.feature.settings.components.InteractionsScreen
import com.markvoronin.immichswipe.feature.settings.components.SettingsToggleRow
import com.markvoronin.immichswipe.feature.settings.components.SwipeActionsScreen
import com.markvoronin.immichswipe.feature.settings.components.LogsScreen
import com.markvoronin.immichswipe.feature.settings.components.CustomPaletteScreen
import com.markvoronin.immichswipe.feature.settings.components.PaletteSelector
import com.markvoronin.immichswipe.feature.settings.components.SettingsClickableItem
import com.markvoronin.immichswipe.feature.settings.components.SettingsExpandableItem
import com.markvoronin.immichswipe.feature.settings.components.SettingsItemGap
import com.markvoronin.immichswipe.feature.settings.components.SettingsItemIcon
import com.markvoronin.immichswipe.feature.settings.components.SettingsSection
import com.markvoronin.immichswipe.feature.settings.components.SettingsToggleItem
import com.markvoronin.immichswipe.feature.settings.components.ThemeModeButton
import com.markvoronin.immichswipe.feature.settings.components.verticalFadingEdges
import com.markvoronin.immichswipe.ui.theme.errorFill
import com.markvoronin.immichswipe.ui.theme.pageBackground
import com.markvoronin.immichswipe.ui.theme.raised
import com.markvoronin.immichswipe.ui.theme.raisedBackground
import com.markvoronin.immichswipe.ui.theme.reliefContainerColor

enum class SettingsSubMenu {
    NONE, INTERACTIONS, SWIPE_ACTIONS, ACTION_BUTTONS, CUSTOM_PALETTE, LOGS
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val resources = LocalResources.current
    val uriHandler = LocalUriHandler.current

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val allGranted = permissions.entries.all { it.value }
        if (!allGranted) {
            viewModel.setSyncLocalDeletion(sync = false)
            Toast.makeText(context, resources.getString(R.string.settings_sync_local_permission_denied), Toast.LENGTH_SHORT).show()
        }
    }

    val permissionDeniedMsg = stringResource(R.string.settings_reminder_permission_denied)
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.setReminderEnabled(true)
        } else {
            Toast.makeText(
                context,
                permissionDeniedMsg,
                Toast.LENGTH_LONG
            ).show()
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        uri?.let {
            val pendingScope = uiState.pendingDatabaseScope ?: DatabaseScope.USER
            context.contentResolver.openOutputStream(it)?.let { outputStream ->
                viewModel.exportDatabase(pendingScope, outputStream, context)
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let {
            context.contentResolver.openInputStream(it)?.let { inputStream ->
                viewModel.importDatabase(inputStream, context)
            }
        }
    }



    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { viewModel.setBackgroundPhoto(it) }
    }
    LaunchedEffect(uiState.hasBackgroundPhotoFailed) {
        if (uiState.hasBackgroundPhotoFailed) {
            Toast.makeText(context, resources.getString(R.string.settings_background_photo_error), Toast.LENGTH_LONG).show()
            viewModel.clearBackgroundPhotoFailure()
        }
    }

    LaunchedEffect(uiState.databaseActionStatus) {
        uiState.databaseActionStatus?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            viewModel.clearDatabaseActionStatus()
        }
    }

    val settingsScrollState = rememberScrollState()

    val activeSubMenu = when {
        uiState.showInteractionsDialog -> SettingsSubMenu.INTERACTIONS
        uiState.showSwipeActionsDialog -> SettingsSubMenu.SWIPE_ACTIONS
        uiState.showActionButtonsDialog -> SettingsSubMenu.ACTION_BUTTONS
        uiState.showCustomPaletteEditor -> SettingsSubMenu.CUSTOM_PALETTE
        uiState.showLogsDialog -> SettingsSubMenu.LOGS
        else -> SettingsSubMenu.NONE
    }

    val closeSubMenu: () -> Unit = {
        when (activeSubMenu) {
            SettingsSubMenu.INTERACTIONS -> viewModel.setShowInteractionsDialog(false)
            SettingsSubMenu.SWIPE_ACTIONS -> viewModel.setShowSwipeActionsDialog(false)
            SettingsSubMenu.ACTION_BUTTONS -> viewModel.setShowActionButtonsDialog(false)
            SettingsSubMenu.CUSTOM_PALETTE -> viewModel.setShowCustomPaletteEditor(false)
            SettingsSubMenu.LOGS -> viewModel.setShowLogs(false)
            SettingsSubMenu.NONE -> Unit
        }
    }

    // Kept out of the sub menus: they stay composed while they animate out, and a handler in there would swallow
    // a second back gesture made before the animation settles.
    BackHandler(enabled = activeSubMenu != SettingsSubMenu.NONE, onBack = closeSubMenu)

    val motionScheme = MaterialTheme.motionScheme
    AnimatedContent(
        targetState = activeSubMenu,
        transitionSpec = {
            val direction = if (targetState != SettingsSubMenu.NONE) 1 else -1
            (slideInHorizontally(animationSpec = motionScheme.defaultSpatialSpec()) { width -> direction * width / 4 } + fadeIn(animationSpec = motionScheme.defaultEffectsSpec()))
                .togetherWith(slideOutHorizontally(animationSpec = motionScheme.defaultSpatialSpec()) { width -> -direction * width / 4 } + fadeOut(animationSpec = motionScheme.defaultEffectsSpec()))
                .using(SizeTransform(clip = false))
        },
        label = "settings_menu_transition"
    ) { subMenu ->
        when (subMenu) {
            SettingsSubMenu.INTERACTIONS -> SettingsPage(
                title = stringResource(R.string.settings_interactions_dialog_title),
                onBack = closeSubMenu
            ) {
                InteractionsScreen(
                    uiState = uiState,
                    viewModel = viewModel,
                    modifier = modifier
                )
            }
            SettingsSubMenu.SWIPE_ACTIONS -> SettingsPage(
                title = stringResource(R.string.settings_section_swipe_actions),
                onBack = closeSubMenu
            ) {
                SwipeActionsScreen(
                    uiState = uiState,
                    viewModel = viewModel,
                    modifier = modifier
                )
            }
            SettingsSubMenu.ACTION_BUTTONS -> SettingsPage(
                title = stringResource(R.string.settings_action_buttons_dialog_title),
                onBack = closeSubMenu
            ) {
                ActionButtonsScreen(
                    uiState = uiState,
                    viewModel = viewModel,
                    modifier = modifier
                )
            }
            SettingsSubMenu.CUSTOM_PALETTE -> SettingsPage(
                title = stringResource(R.string.settings_custom_palette_title),
                onBack = closeSubMenu
            ) {
                CustomPaletteScreen(
                    uiState = uiState,
                    viewModel = viewModel,
                    onBack = closeSubMenu,
                    modifier = modifier
                )
            }
            SettingsSubMenu.LOGS -> SettingsPage(
                title = stringResource(R.string.settings_logs_dialog_title),
                onBack = closeSubMenu
            ) {
                LogsScreen(
                    viewModel = viewModel,
                    modifier = modifier
                )
            }
            SettingsSubMenu.NONE -> SettingsPage(title = stringResource(R.string.settings_title), onBack = onBack) {
                Column(
                    modifier = modifier
                        .fillMaxSize()
                        .pageBackground()
                        .verticalFadingEdges(settingsScrollState, length = 32.dp)
                        .padding(horizontal = 16.dp)
                        .verticalScroll(settingsScrollState)
                ) {
                    Spacer(Modifier.height(16.dp))
                    SettingsSection(title = stringResource(R.string.settings_section_appearance)) {
            Column {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SettingsItemIcon(Icons.Default.Contrast)
                    Spacer(Modifier.width(16.dp))
                    Text(
                        text = stringResource(R.string.settings_theme_label),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(Modifier.height(12.dp))
                SettingsToggleRow {
                    ThemeModeButton(
                        text = stringResource(R.string.settings_theme_system),
                        icon = Icons.Default.SettingsSuggest,
                        selected = uiState.themeMode == AppTheme.SYSTEM,
                        onClick = { viewModel.setThemeMode(AppTheme.SYSTEM) },
                        modifier = Modifier.weight(1f),
                        index = 0, count = 3
                    )
                    ThemeModeButton(
                        text = stringResource(R.string.settings_theme_light),
                        icon = Icons.Default.LightMode,
                        selected = uiState.themeMode == AppTheme.LIGHT,
                        onClick = { viewModel.setThemeMode(AppTheme.LIGHT) },
                        modifier = Modifier.weight(1f),
                        index = 1, count = 3
                    )
                    ThemeModeButton(
                        text = stringResource(R.string.settings_theme_dark),
                        icon = Icons.Default.DarkMode,
                        selected = uiState.themeMode == AppTheme.DARK,
                        onClick = { viewModel.setThemeMode(AppTheme.DARK) },
                        modifier = Modifier.weight(1f),
                        index = 2, count = 3
                    )
                }
            }

            SettingsItemGap()
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SettingsItemIcon(Icons.Default.Layers)
                    Spacer(Modifier.width(16.dp))
                    Text(
                        text = stringResource(R.string.settings_style_label),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(Modifier.height(12.dp))
                SettingsToggleRow {
                    AppStyle.entries.forEachIndexed { index, style ->
                        ThemeModeButton(
                            text = stringResource(style.labelRes),
                            icon = null, // The names are too long to share a third of the row with an icon.
                            selected = uiState.appStyle == style,
                            onClick = { viewModel.setAppStyle(style) },
                            modifier = Modifier.weight(1f),
                            index = index, count = AppStyle.entries.size
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = uiState.appStyle == AppStyle.GLASS,
                enter = expandVertically(motionScheme.defaultSpatialSpec()) + fadeIn(motionScheme.slowEffectsSpec()),
                exit = shrinkVertically(motionScheme.defaultSpatialSpec()) + fadeOut(motionScheme.slowEffectsSpec())
            ) {
                GlassBackgroundSelector(
                    selected = uiState.glassBackground,
                    onSelect = { viewModel.setGlassBackground(it) },
                    onPickPhoto = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                )
            }

            SettingsItemGap()
            PaletteSelector(
                selected = uiState.palette,
                themeMode = uiState.themeMode,
                customSeed = uiState.customPaletteSeed,
                customStyle = uiState.customPaletteStyle,
                onSelect = { viewModel.setPalette(it) },
                onEditCustom = { viewModel.setShowCustomPaletteEditor(true) }
            )
            }
        }



        Spacer(Modifier.height(16.dp))

        SettingsSection(title = stringResource(R.string.settings_section_interaction)) {
            Column {
                SettingsClickableItem(
                    title = stringResource(R.string.settings_interactions_label),
                    subtitle = stringResource(R.string.settings_interactions_desc),
                    icon = Icons.Default.TouchApp,
                    onClick = { viewModel.setShowInteractionsDialog(true) }
                )

                SettingsItemGap()

                SettingsClickableItem(
                    title = stringResource(R.string.settings_section_swipe_actions),
                    subtitle = stringResource(R.string.settings_swipe_actions_desc),
                    icon = Icons.Default.SwipeLeft,
                    onClick = { viewModel.setShowSwipeActionsDialog(true) }
                )

                SettingsItemGap()

                SettingsClickableItem(
                    title = stringResource(R.string.settings_action_buttons_label),
                    subtitle = stringResource(R.string.settings_action_buttons_desc),
                    icon = Icons.Default.AdsClick,
                    onClick = { viewModel.setShowActionButtonsDialog(true) }
                )

                // Deleting local copies needs the system's consent dialogs, which only exist from Android 10.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    SettingsItemGap()

                    SettingsToggleItem(
                        title = stringResource(R.string.settings_sync_local_deletion_label),
                        subtitle = stringResource(R.string.settings_sync_local_deletion_desc),
                        checked = uiState.syncLocalDeletion,
                        onCheckedChange = { checked ->
                            if (checked) {
                                val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                    arrayOf(
                                        Manifest.permission.READ_MEDIA_IMAGES,
                                        Manifest.permission.READ_MEDIA_VIDEO,
                                        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
                                    )
                                } else if (Build.VERSION.SDK_INT >= 33) {
                                    arrayOf(
                                        Manifest.permission.READ_MEDIA_IMAGES,
                                        Manifest.permission.READ_MEDIA_VIDEO
                                    )
                                } else {
                                    arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
                                }
                                permissionLauncher.launch(perms)
                            }
                            viewModel.setSyncLocalDeletion(checked)
                        },
                        icon = Icons.Default.PhonelinkErase
                    )
                }

                SettingsItemGap()

                SettingsToggleItem(
                    title = stringResource(R.string.settings_include_archived_label),
                    subtitle = stringResource(R.string.settings_include_archived_desc),
                    checked = uiState.includeArchived,
                    onCheckedChange = { viewModel.setIncludeArchived(it) },
                    icon = Icons.Default.Archive
                )

                SettingsItemGap()

                SettingsToggleItem(
                    title = stringResource(R.string.settings_sort_others_photos_label),
                    subtitle = stringResource(R.string.settings_sort_others_photos_desc),
                    checked = uiState.sortOthersPhotos,
                    onCheckedChange = { viewModel.setSortOthersPhotos(it) },
                    icon = Icons.Default.People
                )

                SettingsItemGap()

                SettingsExpandableItem(
                    title = stringResource(R.string.settings_video_behavior_label),
                    subtitle = stringResource(R.string.settings_video_behavior_desc),
                    icon = Icons.AutoMirrored.Filled.VolumeUp
                ) {
                    SettingsToggleRow(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                        ThemeModeButton(
                            text = stringResource(R.string.settings_video_pause),
                            icon = Icons.AutoMirrored.Filled.VolumeOff,
                            selected = uiState.playbackBehavior == PlaybackBehavior.PAUSE_OTHERS,
                            onClick = { viewModel.setPlaybackBehavior(PlaybackBehavior.PAUSE_OTHERS) },
                            modifier = Modifier.weight(1f),
                            index = 0, count = 2
                        )
                        ThemeModeButton(
                            text = stringResource(R.string.settings_video_ignore),
                            icon = Icons.AutoMirrored.Filled.VolumeUp,
                            selected = uiState.playbackBehavior == PlaybackBehavior.IGNORE,
                            onClick = { viewModel.setPlaybackBehavior(PlaybackBehavior.IGNORE) },
                            modifier = Modifier.weight(1f),
                            index = 1, count = 2
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // SECTION RAPPEL
        SettingsSection(title = stringResource(R.string.settings_section_reminder)) {
            Column {
                SettingsToggleItem(
                    title = stringResource(R.string.settings_reminder_label),
                    subtitle = stringResource(R.string.settings_reminder_desc),
                    checked = uiState.reminderEnabled,
                    onCheckedChange = { enabled ->
                        val needsPermission = enabled &&
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            ContextCompat.checkSelfPermission(
                                context, Manifest.permission.POST_NOTIFICATIONS
                            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
                        if (needsPermission) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            viewModel.setReminderEnabled(enabled)
                        }
                    },
                    icon = Icons.Default.NotificationsActive
                )

                AnimatedVisibility(
                    visible = uiState.reminderEnabled,
                    enter = fadeIn(MaterialTheme.motionScheme.slowEffectsSpec()) + expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()),
                    exit = fadeOut(MaterialTheme.motionScheme.slowEffectsSpec()) + shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec())
                ) {
                    Column {
                        SettingsItemGap()
                        SettingsExpandableItem(
                            title = stringResource(R.string.settings_reminder_interval_label),
                            subtitle = when (uiState.reminderInterval) {
                                ReminderInterval.OFTEN -> stringResource(R.string.settings_reminder_often_hint)
                                ReminderInterval.RARELY -> stringResource(R.string.settings_reminder_rarely_hint)
                                ReminderInterval.CUSTOM -> pluralStringResource(
                                    R.plurals.settings_reminder_custom_hint,
                                    uiState.reminderCustomMaxDays.toInt(),
                                    uiState.reminderCustomMinDays,
                                    uiState.reminderCustomMaxDays
                                )
                            },
                            icon = Icons.Default.EventRepeat
                        ) {
                            SettingsToggleRow(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                                ThemeModeButton(
                                    text = stringResource(R.string.settings_reminder_often),
                                    icon = Icons.Default.CalendarViewWeek,
                                    selected = uiState.reminderInterval == ReminderInterval.OFTEN,
                                    onClick = { viewModel.setReminderInterval(ReminderInterval.OFTEN) },
                                    modifier = Modifier.weight(1f),
                                    index = 0, count = 3
                                )
                                ThemeModeButton(
                                    text = stringResource(R.string.settings_reminder_rarely),
                                    icon = Icons.Default.CalendarMonth,
                                    selected = uiState.reminderInterval == ReminderInterval.RARELY,
                                    onClick = { viewModel.setReminderInterval(ReminderInterval.RARELY) },
                                    modifier = Modifier.weight(1f),
                                    index = 1, count = 3
                                )
                                // Tapping Custom (even when already selected) opens the range dialog.
                                ThemeModeButton(
                                    text = stringResource(R.string.settings_reminder_custom),
                                    icon = Icons.Default.EditCalendar,
                                    selected = uiState.reminderInterval == ReminderInterval.CUSTOM,
                                    onClick = {
                                        viewModel.setReminderInterval(ReminderInterval.CUSTOM)
                                        viewModel.setShowCustomReminderDialog(true)
                                    },
                                    modifier = Modifier.weight(1f),
                                    index = 2, count = 3
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        SettingsSection(title = stringResource(R.string.settings_section_database)) {
            Column {
                SettingsClickableItem(
                    title = stringResource(R.string.settings_db_delete_label),
                    subtitle = stringResource(R.string.settings_db_delete_desc),
                    icon = Icons.Default.DeleteForever,
                    isDestructive = true,
                    onClick = { viewModel.requestDatabaseAction(DatabaseAction.DELETE, DatabaseScope.USER) }
                )
                SettingsItemGap()
                SettingsClickableItem(
                    title = stringResource(R.string.settings_db_export_label),
                    subtitle = stringResource(R.string.settings_db_export_desc),
                    icon = Icons.Default.FileUpload,
                    onClick = { viewModel.requestDatabaseAction(DatabaseAction.EXPORT, DatabaseScope.USER) }
                )
                SettingsItemGap()
                SettingsClickableItem(
                    title = stringResource(R.string.settings_db_import_label),
                    subtitle = stringResource(R.string.settings_db_import_desc),
                    icon = Icons.Default.FileDownload,
                    onClick = { viewModel.requestDatabaseAction(DatabaseAction.IMPORT, DatabaseScope.ALL) }
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        SettingsSection(title = stringResource(R.string.settings_section_debug)) {
            Column {
                SettingsClickableItem(
                    title = stringResource(R.string.settings_view_logs_label),
                    subtitle = stringResource(R.string.settings_view_logs_desc),
                    icon = Icons.Default.History,
                    onClick = { viewModel.setShowLogs(true) }
                )
                SettingsItemGap()
                SettingsClickableItem(
                    title = stringResource(R.string.settings_clear_cache_label),
                    subtitle = stringResource(R.string.settings_clear_cache_desc),
                    icon = Icons.Default.DeleteSweep,
                    isDestructive = true,
                    onClick = { viewModel.setShowClearCacheConfirmation(true) }
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        val replayToastText = stringResource(R.string.tutorial_replay_toast)

        SettingsSection(title = stringResource(R.string.settings_section_about)) {
            Column {
                SettingsClickableItem(
                    title = stringResource(R.string.tutorial_replay_title),
                    subtitle = stringResource(R.string.tutorial_replay_desc),
                    icon = Icons.Default.TouchApp,
                    onClick = {
                        viewModel.resetTutorials()
                        Toast.makeText(context, replayToastText, Toast.LENGTH_SHORT).show()
                    }
                )
                SettingsItemGap()
                SettingsClickableItem(
                    title = stringResource(R.string.settings_privacy_policy_label),
                    subtitle = stringResource(R.string.settings_privacy_policy_desc),
                    icon = Icons.Default.PrivacyTip,
                    onClick = { uriHandler.openUri("https://github.com/markvoronin354/immich-swipe-apk/blob/HEAD/PRIVACY_POLICY.md") }
                )
                SettingsItemGap()
                SettingsClickableItem(
                    title = stringResource(R.string.settings_source_code_label),
                    subtitle = stringResource(R.string.settings_source_code_desc),
                    icon = Icons.Default.Code,
                    onClick = { uriHandler.openUri("https://github.com/markvoronin354/immich-swipe-apk") }
                )
                SettingsItemGap()
                SettingsClickableItem(
                    title = stringResource(R.string.settings_report_bug_label),
                    subtitle = stringResource(R.string.settings_report_bug_desc),
                    icon = Icons.Default.BugReport,
                    onClick = { uriHandler.openUri("https://github.com/markvoronin354/immich-swipe-apk/issues/new?template=bug_report.md") }
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        Surface(
            onClick = { uriHandler.openUri("https://ko-fi.com/markvoronin354") },
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .raised(CircleShape),
            shape = CircleShape,
            color = reliefContainerColor(MaterialTheme.colorScheme.surfaceContainerHigh),
            tonalElevation = 0.dp
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.VolunteerActivism,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.settings_buy_me_a_coffee),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        SettingsSection(title = stringResource(R.string.settings_section_account)) {
            var showLogoutConfirmation by remember { mutableStateOf(false) }
            var showRemoveAllConfirmation by remember { mutableStateOf(false) }

            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    UserAvatar(
                        userId = null,
                        baseUrl = "",
                        name = uiState.userName,
                        avatarColorName = null,
                        modifier = Modifier.size(40.dp)
                    )
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text(text = uiState.userName, style = MaterialTheme.typography.titleMedium)
                        Text(text = stringResource(R.string.profile_connected_label), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                    }
                }
                if (uiState.savedAccountsCount <= 1) {
                    Spacer(Modifier.height(24.dp))
                    AppButton(
                        onClick = { showLogoutConfirmation = true },
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = errorFill(),
                        contentColor = MaterialTheme.colorScheme.onError
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.profile_logout_button), fontWeight = FontWeight.Bold)
                    }
                } else {
                    Spacer(Modifier.height(24.dp))
                    AppButton(
                        onClick = { showRemoveAllConfirmation = true },
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = errorFill(),
                        contentColor = MaterialTheme.colorScheme.onError
                    ) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.profile_remove_all_accounts_button), fontWeight = FontWeight.Bold)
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
                                viewModel.logout()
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

            if (showRemoveAllConfirmation) {
                AppAlertDialog(
                    onDismissRequest = { showRemoveAllConfirmation = false },
                    icon = {
                        // Same gem shape and error color as the destructive settings rows.
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .raisedBackground(errorFill(), MaterialShapes.Gem.toShape()),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteSweep,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onError
                            )
                        }
                    },
                    title = {
                        Text(
                            text = stringResource(R.string.profile_remove_all_accounts_confirm_title),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    },
                    text = {
                        Text(stringResource(R.string.profile_remove_all_accounts_confirm_msg))
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                showRemoveAllConfirmation = false
                                viewModel.removeAllAccounts()
                            },
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Text(stringResource(R.string.profile_remove_all_accounts_button))
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showRemoveAllConfirmation = false }) {
                            Text(stringResource(R.string.common_cancel))
                        }
                    }
                )
            }
        }

        Spacer(Modifier.navigationBarsPadding().height(24.dp))
            }
        }
        }
    }

    uiState.pendingDatabaseAction?.let { action ->
        val pendingScope = uiState.pendingDatabaseScope ?: DatabaseScope.USER
        DatabaseActionDialog(
            action = action,
            scope = pendingScope,
            userName = uiState.userName,
            onScopeChange = { act, sc -> viewModel.requestDatabaseAction(act, sc) },
            onConfirm = { act, sc ->
                when(act) {
                    DatabaseAction.DELETE -> viewModel.executeDelete(sc, context)
                    DatabaseAction.EXPORT -> {
                        val fileName = "immich_swipe_backup_${if(sc == DatabaseScope.ALL) "total" else "user"}_${System.currentTimeMillis()}.json"
                        exportLauncher.launch(fileName)
                    }
                    DatabaseAction.IMPORT -> importLauncher.launch("application/json")
                }
            },
            onDismiss = { viewModel.dismissDatabaseConfirmation() }
        )
    }

    if (uiState.showClearCacheConfirmation) {
        ClearCacheDialog(
            context = context,
            onConfirm = { ctx -> viewModel.clearAppCache(ctx) },
            onDismiss = { viewModel.setShowClearCacheConfirmation(false) }
        )
    }

    if (uiState.showCustomReminderDialog) {
        CustomReminderDialog(
            initialMinDays = uiState.reminderCustomMinDays,
            initialMaxDays = uiState.reminderCustomMaxDays,
            onConfirm = { minDays, maxDays ->
                viewModel.setCustomReminderRange(minDays, maxDays)
                viewModel.setShowCustomReminderDialog(false)
            },
            onDismiss = { viewModel.setShowCustomReminderDialog(false) }
        )
    }
}

/** One settings page with its own top bar, so the bar slides along with the page between submenus. */
@Composable
private fun SettingsPage(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier = Modifier.fillMaxSize()) {
        AppTopBar(title = { AppTopBarTitle(title) }, onBack = onBack)
        content()
    }
}
