package com.yet1other.bit.ui.screens.tab.settings.dialog.confirm

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.tooling.preview.Preview
import com.yet1other.bit.feature.tab.settings.dialog.confirm.ConfirmComponent
import com.yet1other.bit.feature.tab.settings.dialog.confirm.PreviewConfirmComponent
import com.yet1other.bit.resources.AppTheme
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.ic_bluetooth_disabled
import com.yet1other.bit.resources.settings_mesh_off_body
import com.yet1other.bit.resources.settings_mesh_off_confirm
import com.yet1other.bit.resources.settings_mesh_off_title
import com.yet1other.bit.ui.common.ConfirmDialog
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * A settings confirmation (ConfirmComponent) drawn with the design system's ConfirmDialog: [icon], [title], [text],
 * Cancel and [confirmLabel]. A tap outside or Back cancels. The parent's Dialog type supplies the words.
 */
@Composable
internal fun ConfirmDialogContent(
    component: ConfirmComponent,
    title: String,
    confirmLabel: String,
    modifier: Modifier = Modifier,
    text: String? = null,
    icon: Painter? = null,
) {
    ConfirmDialog(
        title = title,
        confirmLabel = confirmLabel,
        onConfirm = component::onConfirmClicked,
        onDismissRequest = component::onCancelClicked,
        modifier = modifier,
        text = text,
        icon = icon,
    )
}

@Composable
private fun PreviewConfirm() {
    ConfirmDialogContent(
        component = PreviewConfirmComponent(),
        title = stringResource(Res.string.settings_mesh_off_title),
        confirmLabel = stringResource(Res.string.settings_mesh_off_confirm),
        text = stringResource(Res.string.settings_mesh_off_body),
        icon = painterResource(Res.drawable.ic_bluetooth_disabled),
    )
}

@Preview
@Composable
private fun ConfirmDialogLightPreview() {
    AppTheme(darkTheme = false) { PreviewConfirm() }
}

@Preview
@Composable
private fun ConfirmDialogDarkPreview() {
    AppTheme(darkTheme = true) { PreviewConfirm() }
}
