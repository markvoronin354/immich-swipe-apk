package com.markvoronin.immichswipe.feature.settings.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Hd
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material.icons.filled.PhotoSizeSelectLarge
import androidx.compose.material.icons.filled.SouthEast
import androidx.compose.material.icons.filled.SouthWest
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.markvoronin.immichswipe.R
import com.markvoronin.immichswipe.core.ActionButtonSize
import com.markvoronin.immichswipe.core.ButtonStackOrientation
import com.markvoronin.immichswipe.core.ButtonStackStyle
import com.markvoronin.immichswipe.core.CornerButtonVisibility
import com.markvoronin.immichswipe.core.IconPosition
import com.markvoronin.immichswipe.core.ImmichOpenMode
import com.markvoronin.immichswipe.feature.common.AppAlertDialog
import com.markvoronin.immichswipe.feature.common.AppOutlinedButton
import com.markvoronin.immichswipe.feature.settings.SettingsUiState
import com.markvoronin.immichswipe.feature.settings.SettingsViewModel
import com.markvoronin.immichswipe.feature.swipe.components.ActionButtonSizePreview
import com.markvoronin.immichswipe.ui.theme.hasOwnSurfaces
import com.markvoronin.immichswipe.ui.theme.raisedBackground
import java.text.NumberFormat
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ActionButtonsScreen(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    var showResetDialog by remember { mutableStateOf(false) }

    if (showResetDialog) {
        AppAlertDialog(
            onDismissRequest = { showResetDialog = false },
            icon = {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .raisedBackground(MaterialTheme.colorScheme.primary, MaterialShapes.Gem.toShape()),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.RestartAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
            },
            title = {
                Text(
                    text = stringResource(R.string.settings_action_buttons_reset_title),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            text = { Text(stringResource(R.string.settings_action_buttons_reset_msg)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetDialog = false
                        viewModel.resetActionButtons()
                    }
                ) {
                    Text(stringResource(R.string.settings_action_buttons_reset_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalFadingEdges(scrollState, length = 32.dp)
            .padding(horizontal = 16.dp)
            .verticalScroll(scrollState)
    ) {
        Spacer(Modifier.height(16.dp))

        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ButtonVisibilityCard(
                visibility = uiState.buttonVisibility,
                onVisibilitySelected = { viewModel.setButtonVisibility(it) }
            )

            ButtonSizeCard(
                percent = uiState.actionButtonSize,
                onPercentSelected = { viewModel.setActionButtonSize(it) }
            )

            ButtonStackingCard(
                orientation = uiState.buttonStackOrientation,
                onOrientationSelected = { viewModel.setButtonStackOrientation(it) },
                style = uiState.buttonStackStyle,
                onStyleSelected = { viewModel.setButtonStackStyle(it) }
            )

            IconPositionPickerCard(
                title = stringResource(R.string.settings_fullscreen_pos_label),
                icon = Icons.Default.Fullscreen,
                selectedPosition = uiState.fullscreenButtonPosition,
                onPositionSelected = { viewModel.setFullscreenButtonPosition(it) },
                showIcon = uiState.showFullscreenButton,
                onShowIconChange = { viewModel.setShowFullscreenButton(it) }
            )

            IconPositionPickerCard(
                title = stringResource(R.string.swipe_details),
                icon = Icons.Default.Info,
                selectedPosition = uiState.infoButtonPosition,
                onPositionSelected = { viewModel.setInfoButtonPosition(it) },
                showIcon = uiState.showInfoButton,
                onShowIconChange = { viewModel.setShowInfoButton(it) }
            )

            IconPositionPickerCard(
                title = stringResource(R.string.settings_rotation_pos_label),
                icon = Icons.AutoMirrored.Filled.RotateRight,
                selectedPosition = uiState.rotationButtonPosition,
                onPositionSelected = { viewModel.setRotationButtonPosition(it) },
                showIcon = uiState.showRotationButton,
                onShowIconChange = { viewModel.setShowRotationButton(it) }
            )

            ImmichCardAction(
                title = stringResource(R.string.settings_card_immich),
                icon = Icons.AutoMirrored.Filled.OpenInNew,
                selectedPosition = uiState.immichButtonPosition,
                onPositionSelected = { viewModel.setImmichButtonPosition(it) },
                showIcon = uiState.showImmichButton,
                onShowIconChange = { viewModel.setShowImmichButton(it) },
                openMode = uiState.immichOpenMode,
                onOpenModeSelected = { viewModel.setImmichOpenMode(it) }
            )

            IconPositionPickerCard(
                title = stringResource(R.string.settings_mute_pos_label),
                icon = Icons.AutoMirrored.Filled.VolumeOff,
                selectedPosition = uiState.muteButtonPosition,
                onPositionSelected = { viewModel.setMuteButtonPosition(it) },
                showIcon = uiState.showMuteButton,
                onShowIconChange = { viewModel.setShowMuteButton(it) }
            )

            IconPositionPickerCard(
                title = stringResource(R.string.settings_download_pos_label),
                icon = Icons.Default.FileDownload,
                selectedPosition = uiState.downloadButtonPosition,
                onPositionSelected = { viewModel.setDownloadButtonPosition(it) },
                showIcon = uiState.showDownloadButton,
                onShowIconChange = { viewModel.setShowDownloadButton(it) }
            )

            IconPositionPickerCard(
                title = stringResource(R.string.settings_share_pos_label),
                icon = Icons.Default.Share,
                selectedPosition = uiState.shareButtonPosition,
                onPositionSelected = { viewModel.setShareButtonPosition(it) },
                showIcon = uiState.showShareButton,
                onShowIconChange = { viewModel.setShowShareButton(it) }
            )

            IconPositionPickerCard(
                title = stringResource(R.string.settings_people_pos_label),
                icon = Icons.Default.Face,
                selectedPosition = uiState.peopleButtonPosition,
                onPositionSelected = { viewModel.setPeopleButtonPosition(it) },
                showIcon = uiState.showPeopleButton,
                onShowIconChange = { viewModel.setShowPeopleButton(it) }
            )

            IconPositionPickerCard(
                title = stringResource(R.string.settings_full_size_pos_label),
                icon = Icons.Default.Hd,
                selectedPosition = uiState.fullSizeButtonPosition,
                onPositionSelected = { viewModel.setFullSizeButtonPosition(it) },
                showIcon = uiState.showFullSizeButton,
                onShowIconChange = { viewModel.setShowFullSizeButton(it) },
                extraContent = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PushPin,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = stringResource(R.string.settings_keep_full_resolution),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        SettingsSwitch(
                            checked = uiState.keepFullResolution,
                            onCheckedChange = { viewModel.setKeepFullResolution(it) },
                            modifier = Modifier.scale(0.8f)
                        )
                    }
                }
            )

            AppOutlinedButton(
                onClick = { showResetDialog = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.settings_action_buttons_reset_label))
            }
        }

        Spacer(Modifier.navigationBarsPadding().height(24.dp))
    }
}

@Composable
fun IconPositionPickerCard(
    title: String,
    icon: ImageVector,
    selectedPosition: IconPosition,
    onPositionSelected: (IconPosition) -> Unit,
    showIcon: Boolean,
    onShowIconChange: (Boolean) -> Unit,
    isBeta: Boolean = false,
    extraContent: (@Composable () -> Unit)? = null
) {
    SettingsCard {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SettingsItemIcon(icon, checked = showIcon, size = 38.dp, iconSize = 20.dp)

                    Column {
                        if (isBeta) {
                            BetaBadge()
                            Spacer(Modifier.height(2.dp))
                        }
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (showIcon) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                SettingsSwitch(
                    checked = showIcon,
                    onCheckedChange = onShowIconChange,
                    modifier = Modifier.scale(0.8f)
                )
            }

            AnimatedVisibility(
                visible = showIcon,
                enter = fadeIn(MaterialTheme.motionScheme.slowEffectsSpec()) + expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()),
                exit = fadeOut(MaterialTheme.motionScheme.slowEffectsSpec()) + shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec())
            ) {
                Column {
                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                    Spacer(Modifier.height(12.dp))

                    SettingsToggleGrid {
                        Row(horizontalArrangement = Arrangement.spacedBy(toggleGap())) {
                            CornerButton(
                                position = IconPosition.TOP_LEFT,
                                selected = selectedPosition == IconPosition.TOP_LEFT,
                                onClick = { onPositionSelected(IconPosition.TOP_LEFT) }
                            )
                            CornerButton(
                                position = IconPosition.TOP_RIGHT,
                                selected = selectedPosition == IconPosition.TOP_RIGHT,
                                onClick = { onPositionSelected(IconPosition.TOP_RIGHT) }
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(toggleGap())) {
                            CornerButton(
                                position = IconPosition.BOTTOM_LEFT,
                                selected = selectedPosition == IconPosition.BOTTOM_LEFT,
                                onClick = { onPositionSelected(IconPosition.BOTTOM_LEFT) }
                            )
                            CornerButton(
                                position = IconPosition.BOTTOM_RIGHT,
                                selected = selectedPosition == IconPosition.BOTTOM_RIGHT,
                                onClick = { onPositionSelected(IconPosition.BOTTOM_RIGHT) }
                            )
                        }
                    }

                    if (extraContent != null) {
                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                        Spacer(Modifier.height(8.dp))
                        extraContent()
                    }
                }
            }
        }
    }
}

private val IconPosition.labelRes: Int
    get() = when (this) {
        IconPosition.TOP_LEFT -> R.string.settings_pos_top_left
        IconPosition.TOP_RIGHT -> R.string.settings_pos_top_right
        IconPosition.BOTTOM_LEFT -> R.string.settings_pos_bottom_left
        IconPosition.BOTTOM_RIGHT -> R.string.settings_pos_bottom_right
    }

@Composable
fun CornerButton(
    position: IconPosition,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val outer = 24.dp
    val inner = 6.dp
    val top = position == IconPosition.TOP_LEFT || position == IconPosition.TOP_RIGHT
    val left = position == IconPosition.TOP_LEFT || position == IconPosition.BOTTOM_LEFT
    fun cornerShape(inner: Dp) = RoundedCornerShape(
        topStart = if (top && left) outer else inner,
        topEnd = if (top && !left) outer else inner,
        bottomStart = if (!top && left) outer else inner,
        bottomEnd = if (!top && !left) outer else inner
    )
    SettingsToggleButton(
        selected = selected,
        onClick = onClick,
        modifier = modifier.width(125.dp),
        tileShape = cornerShape(inner),
        checkedTileShape = cornerShape(14.dp)
    ) {
        val edge = if (left) Alignment.Start else Alignment.End
        val arrow: @Composable () -> Unit = {
            AnimatedVisibility(
                visible = selected,
                enter = fadeIn(MaterialTheme.motionScheme.slowEffectsSpec()) + expandHorizontally(MaterialTheme.motionScheme.defaultSpatialSpec(), expandFrom = edge),
                exit = fadeOut(MaterialTheme.motionScheme.slowEffectsSpec()) + shrinkHorizontally(MaterialTheme.motionScheme.defaultSpatialSpec(), shrinkTowards = edge)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!left) Spacer(Modifier.width(6.dp))
                    Icon(
                        imageVector = when (position) {
                            IconPosition.TOP_LEFT -> Icons.Default.NorthWest
                            IconPosition.TOP_RIGHT -> Icons.Default.NorthEast
                            IconPosition.BOTTOM_LEFT -> Icons.Default.SouthWest
                            IconPosition.BOTTOM_RIGHT -> Icons.Default.SouthEast
                        },
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    if (left) Spacer(Modifier.width(6.dp))
                }
            }
        }
        if (left) arrow()
        Text(
            text = stringResource(position.labelRes),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
        if (!left) arrow()
    }
}

@Composable
fun ImmichCardAction(
    title: String,
    icon: ImageVector,
    selectedPosition: IconPosition,
    onPositionSelected: (IconPosition) -> Unit,
    showIcon: Boolean,
    onShowIconChange: (Boolean) -> Unit,
    openMode: ImmichOpenMode,
    onOpenModeSelected: (ImmichOpenMode) -> Unit
) {
    SettingsCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SettingsItemIcon(icon, checked = showIcon, size = 38.dp, iconSize = 20.dp)
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (showIcon) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                SettingsSwitch(
                    checked = showIcon,
                    onCheckedChange = onShowIconChange,
                    modifier = Modifier.scale(0.8f)
                )
            }

            AnimatedVisibility(
                visible = showIcon,
                enter = fadeIn(MaterialTheme.motionScheme.slowEffectsSpec()) + expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()),
                exit = fadeOut(MaterialTheme.motionScheme.slowEffectsSpec()) + shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec())
            ) {
                Column {
                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Spacer(Modifier.height(12.dp))

                    Text(
                        text = stringResource(R.string.settings_immich_pos_label),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )

                    SettingsToggleGrid {
                        Row(horizontalArrangement = Arrangement.spacedBy(toggleGap())) {
                            CornerButton(
                                position = IconPosition.TOP_LEFT,
                                selected = selectedPosition == IconPosition.TOP_LEFT,
                                onClick = { onPositionSelected(IconPosition.TOP_LEFT) }
                            )
                            CornerButton(
                                position = IconPosition.TOP_RIGHT,
                                selected = selectedPosition == IconPosition.TOP_RIGHT,
                                onClick = { onPositionSelected(IconPosition.TOP_RIGHT) }
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(toggleGap())) {
                            CornerButton(
                                position = IconPosition.BOTTOM_LEFT,
                                selected = selectedPosition == IconPosition.BOTTOM_LEFT,
                                onClick = { onPositionSelected(IconPosition.BOTTOM_LEFT) }
                            )
                            CornerButton(
                                position = IconPosition.BOTTOM_RIGHT,
                                selected = selectedPosition == IconPosition.BOTTOM_RIGHT,
                                onClick = { onPositionSelected(IconPosition.BOTTOM_RIGHT) }
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    Text(
                        text = stringResource(R.string.settings_immich_open_mode_label),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )

                    SettingsToggleGrid {
                        Row(horizontalArrangement = Arrangement.spacedBy(toggleGap())) {
                            OpenModeButton(
                                text = stringResource(R.string.settings_immich_open_mode_app),
                                icon = Icons.Default.PhoneAndroid,
                                selected = openMode == ImmichOpenMode.APP,
                                onClick = { onOpenModeSelected(ImmichOpenMode.APP) },
                                index = 0, count = 2
                            )
                            OpenModeButton(
                                text = stringResource(R.string.settings_immich_open_mode_web),
                                icon = Icons.Default.Language,
                                selected = openMode == ImmichOpenMode.WEB,
                                onClick = { onOpenModeSelected(ImmichOpenMode.WEB) },
                                index = 1, count = 2
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.TouchApp,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(
                                if (openMode == ImmichOpenMode.APP) R.string.settings_immich_long_press_web
                                else R.string.settings_immich_long_press_app
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun OpenModeButton(
    text: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    index: Int = 0,
    count: Int = 1
) {
    SettingsToggleButton(
        selected = selected,
        onClick = onClick,
        modifier = modifier.width(125.dp),
        index = index,
        count = count
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
fun BetaBadge(
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
    ) {
        Text(
            text = stringResource(R.string.common_beta),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

/** Whether the corner buttons stay on the card or come with a tap, with a line on what the taps then do. */
@Composable
private fun ButtonVisibilityCard(visibility: CornerButtonVisibility, onVisibilitySelected: (CornerButtonVisibility) -> Unit) {
    val isHidden = visibility == CornerButtonVisibility.HIDDEN
    SettingsCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SettingsItemIcon(
                    if (isHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    size = 38.dp,
                    iconSize = 20.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_button_visibility_label),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(
                            if (isHidden) R.string.settings_button_visibility_hidden_desc
                            else R.string.settings_button_visibility_shown_desc
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            SettingsToggleRow {
                ThemeModeButton(
                    text = stringResource(R.string.settings_button_visibility_shown),
                    icon = Icons.Default.Visibility,
                    selected = !isHidden,
                    onClick = { onVisibilitySelected(CornerButtonVisibility.SHOWN) },
                    modifier = Modifier.weight(1f),
                    index = 0, count = 2
                )
                ThemeModeButton(
                    text = stringResource(R.string.settings_button_visibility_hidden),
                    icon = Icons.Default.VisibilityOff,
                    selected = isHidden,
                    onClick = { onVisibilitySelected(CornerButtonVisibility.HIDDEN) },
                    modifier = Modifier.weight(1f),
                    index = 1, count = 2
                )
            }
        }
    }
}

/** A slider for the size of the buttons on the card, below a sample of them that follows it. */
@Composable
private fun ButtonSizeCard(percent: Int, onPercentSelected: (Int) -> Unit) {
    // Follows the drag; the setting is only saved once the slider is let go.
    var current by remember(percent) { mutableIntStateOf(percent) }
    val range = ActionButtonSize.RANGE
    val label = stringResource(R.string.settings_button_size_label)
    val value = NumberFormat.getPercentInstance().format(current / 100.0)

    SettingsCard {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SettingsItemIcon(Icons.Default.PhotoSizeSelectLarge, size = 38.dp, iconSize = 20.dp)
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            ActionButtonSizePreview(current)

            SettingsSlider(
                value = (current - range.first).toFloat() / (range.last - range.first),
                onValueChange = { fraction ->
                    val exact = range.first + fraction * (range.last - range.first)
                    current = (exact / ActionButtonSize.STEP).roundToInt() * ActionButtonSize.STEP
                },
                onValueChangeFinished = { onPercentSelected(current) },
                modifier = Modifier.semantics {
                    contentDescription = label
                    stateDescription = value
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ButtonStackingCard(
    orientation: ButtonStackOrientation,
    onOrientationSelected: (ButtonStackOrientation) -> Unit,
    style: ButtonStackStyle,
    onStyleSelected: (ButtonStackStyle) -> Unit
) {
    SettingsCard {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SettingsItemIcon(Icons.Default.Layers, size = 38.dp, iconSize = 20.dp)

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_button_stacking_label),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.settings_button_stacking_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            )
            Spacer(Modifier.height(12.dp))

            StackingSectionLabel(stringResource(R.string.settings_button_stacking_direction))
            SettingsToggleRow {
                StackToggleButton(
                    text = stringResource(R.string.settings_button_stacking_horizontal),
                    selected = orientation == ButtonStackOrientation.HORIZONTAL,
                    icon = { HorizontalCirclesIcon(tint = it) },
                    onClick = { onOrientationSelected(ButtonStackOrientation.HORIZONTAL) },
                    modifier = Modifier.weight(1f),
                    index = 0, count = 2
                )
                StackToggleButton(
                    text = stringResource(R.string.settings_button_stacking_vertical),
                    selected = orientation == ButtonStackOrientation.VERTICAL,
                    icon = { VerticalCirclesIcon(tint = it) },
                    onClick = { onOrientationSelected(ButtonStackOrientation.VERTICAL) },
                    modifier = Modifier.weight(1f),
                    index = 1, count = 2
                )
            }

            Spacer(Modifier.height(16.dp))

            StackingSectionLabel(stringResource(R.string.settings_button_style_label))
            SettingsToggleRow {
                StackToggleButton(
                    text = stringResource(R.string.settings_button_style_connected),
                    selected = style == ButtonStackStyle.CONNECTED,
                    icon = { ConnectedPillIcon(tint = it) },
                    onClick = { onStyleSelected(ButtonStackStyle.CONNECTED) },
                    modifier = Modifier.weight(1f),
                    index = 0, count = 2
                )
                StackToggleButton(
                    text = stringResource(R.string.settings_button_style_separate),
                    selected = style == ButtonStackStyle.SEPARATE,
                    icon = { SeparateCirclesIcon(tint = it) },
                    onClick = { onStyleSelected(ButtonStackStyle.SEPARATE) },
                    modifier = Modifier.weight(1f),
                    index = 1, count = 2
                )
            }
        }
    }
}

@Composable
private fun StackingSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
    )
}

@Composable
fun HorizontalCirclesIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(18.dp)
) {
    Canvas(modifier = modifier) {
        val radius = size.height * 0.16f
        val cy = size.height / 2f
        val cx1 = size.width * 0.22f
        val cx2 = size.width * 0.78f
        drawCircle(color = tint, radius = radius, center = Offset(cx1, cy))
        drawCircle(color = tint, radius = radius, center = Offset(cx2, cy))
    }
}

@Composable
fun VerticalCirclesIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(18.dp)
) {
    Canvas(modifier = modifier) {
        val radius = size.width * 0.16f
        val cx = size.width / 2f
        val cy1 = size.height * 0.22f
        val cy2 = size.height * 0.78f
        drawCircle(color = tint, radius = radius, center = Offset(cx, cy1))
        drawCircle(color = tint, radius = radius, center = Offset(cx, cy2))
    }
}

@Composable
fun ConnectedPillIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(18.dp)
) {
    Canvas(modifier = modifier) {
        val stroke = size.minDimension * 0.1f
        val height = size.height * 0.5f
        val top = (size.height - height) / 2f
        drawRoundRect(
            color = tint,
            topLeft = Offset(size.width * 0.06f, top),
            size = Size(size.width * 0.88f, height),
            cornerRadius = CornerRadius(height / 2f),
            style = Stroke(width = stroke)
        )
        drawLine(
            color = tint,
            start = Offset(size.width / 2f, top),
            end = Offset(size.width / 2f, top + height),
            strokeWidth = stroke
        )
    }
}

@Composable
fun SeparateCirclesIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(18.dp)
) {
    Canvas(modifier = modifier) {
        val radius = size.width * 0.19f
        val cy = size.height / 2f
        val stroke = Stroke(width = size.minDimension * 0.1f)
        drawCircle(color = tint, radius = radius, center = Offset(size.width * 0.25f, cy), style = stroke)
        drawCircle(color = tint, radius = radius, center = Offset(size.width * 0.75f, cy), style = stroke)
    }
}

@Composable
fun StackToggleButton(
    text: String,
    selected: Boolean,
    icon: @Composable (tint: Color) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    index: Int = 0,
    count: Int = 1
) {
    val tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.outline

    SettingsToggleButton(
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        index = index,
        count = count
    ) {
        AnimatedVisibility(
            visible = selected,
            enter = fadeIn(MaterialTheme.motionScheme.slowEffectsSpec()) + expandHorizontally(MaterialTheme.motionScheme.defaultSpatialSpec(), expandFrom = Alignment.Start),
            exit = fadeOut(MaterialTheme.motionScheme.slowEffectsSpec()) + shrinkHorizontally(MaterialTheme.motionScheme.defaultSpatialSpec(), shrinkTowards = Alignment.Start)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                icon(if (hasOwnSurfaces()) LocalContentColor.current else tint)
                Spacer(Modifier.width(8.dp))
            }
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}
