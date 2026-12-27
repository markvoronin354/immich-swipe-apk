package com.markvoronin.immichswipe.feature.common

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.markvoronin.immichswipe.ui.theme.ReliefDepth
import com.markvoronin.immichswipe.ui.theme.blurAndDimBehindDialog
import com.markvoronin.immichswipe.ui.theme.castShadow
import com.markvoronin.immichswipe.ui.theme.dialogPane
import com.markvoronin.immichswipe.ui.theme.hasOwnSurfaces
import com.markvoronin.immichswipe.ui.theme.isGlass
import com.markvoronin.immichswipe.ui.theme.paneContainerColor
import com.markvoronin.immichswipe.ui.theme.solidPane

private val PanelShape = RoundedCornerShape(28.dp)

/** The panel of a dialog that is laid out by hand. */
@Composable
internal fun DialogPanel(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Panel(if (isGlass()) modifier.dialogPane(PanelShape) else modifier.castShadow(PanelShape, ReliefDepth.HIGH), content)
}

/** One of several panels of a dialog, which has called [blurAndDimBehindDialog] itself to know if it [isBlurredBehind]. */
@Composable
internal fun DialogPanel(isBlurredBehind: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Panel(
        if (isGlass()) modifier.solidPane(PanelShape, isBlurred = isBlurredBehind) else modifier.castShadow(PanelShape, ReliefDepth.HIGH),
        content
    )
}

@Composable
private fun Panel(modifier: Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier = modifier,
        shape = PanelShape,
        color = paneContainerColor(MaterialTheme.colorScheme.surfaceContainerLow),
        shadowElevation = if (hasOwnSurfaces()) 0.dp else 10.dp,
        content = content
    )
}

/** Material's dialog, on a pane in the glass style. */
@Composable
internal fun AppAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: @Composable (() -> Unit)? = null,
    icon: @Composable (() -> Unit)? = null,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
    containerColor: Color = AlertDialogDefaults.containerColor,
    properties: DialogProperties = DialogProperties()
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = confirmButton,
        modifier = modifier.dialogPane(AlertDialogDefaults.shape),
        dismissButton = dismissButton,
        icon = icon,
        title = title,
        text = text,
        containerColor = paneContainerColor(containerColor),
        properties = properties
    )
}
