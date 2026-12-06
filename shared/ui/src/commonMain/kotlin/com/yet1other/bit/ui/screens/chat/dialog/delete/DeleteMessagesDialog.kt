package com.yet1other.bit.ui.screens.chat.dialog.delete

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.tooling.preview.Preview
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.yet1other.bit.feature.chat.dialog.delete.DeleteMessagesComponent
import com.yet1other.bit.feature.chat.dialog.delete.PreviewDeleteMessagesComponent
import com.yet1other.bit.resources.AppTheme
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.*
import com.yet1other.bit.ui.common.ConfirmDialog
import com.yet1other.bit.ui.screens.chat.sheet.sheetPeerName
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Delete on this phone (Chat.dc.html "delete-confirm"): "Delete this message on this phone?" or "Delete 2 messages on
 * this phone?", "It stays on Sam's phone. You cannot undo this.", Cancel and Delete in the error colour.
 */
@Composable
internal fun DeleteMessagesDialog(component: DeleteMessagesComponent) {
    val model by component.model.subscribeAsState()
    val peer = sheetPeerName(model.peer)
    val one = model.count <= 1
    ConfirmDialog(
        title = if (one) {
            stringResource(Res.string.chatsheet_delete_one_title)
        } else {
            pluralStringResource(Res.plurals.chatsheet_delete_many_title, model.count, model.count)
        },
        text = stringResource(if (one) Res.string.chatsheet_delete_one_body else Res.string.chatsheet_delete_many_body, peer),
        confirmLabel = stringResource(Res.string.chatsheet_delete_confirm),
        onConfirm = component::onDeleteClicked,
        onDismissRequest = component::onCancelClicked,
        destructive = true,
    )
}

@Preview
@Composable
private fun DeleteMessagesLightPreview() {
    AppTheme(darkTheme = false) { DeleteMessagesDialog(PreviewDeleteMessagesComponent(count = 1)) }
}

@Preview
@Composable
private fun DeleteMessagesDarkPreview() {
    AppTheme(darkTheme = true) { DeleteMessagesDialog(PreviewDeleteMessagesComponent(count = 2)) }
}
