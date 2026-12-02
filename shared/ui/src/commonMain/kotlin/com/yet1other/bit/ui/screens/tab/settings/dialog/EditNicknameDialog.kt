package com.yet1other.bit.ui.screens.tab.settings.dialog

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.yet1other.bit.feature.tab.settings.dialog.EditNicknameComponent
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.action_cancel
import com.yet1other.bit.resources.action_save
import com.yet1other.bit.resources.nickname_title
import com.yet1other.bit.resources.ob_nickname_error
import com.yet1other.bit.resources.ob_nickname_help
import org.jetbrains.compose.resources.stringResource

/** C10 Edit nickname: its own component, which checks and stores the name. */
@Composable
internal fun EditNicknameDialog(component: EditNicknameComponent) {
    val model by component.model.subscribeAsState()

    AlertDialog(
        onDismissRequest = component::onCancelClicked,
        confirmButton = { TextButton(onClick = component::onSaveClicked) { Text(stringResource(Res.string.action_save)) } },
        dismissButton = { TextButton(onClick = component::onCancelClicked) { Text(stringResource(Res.string.action_cancel)) } },
        title = { Text(stringResource(Res.string.nickname_title)) },
        text = {
            TextField(
                value = model.text,
                onValueChange = component::onTextChanged,
                isError = model.error,
                singleLine = true,
                supportingText = {
                    Text(stringResource(if (model.error) Res.string.ob_nickname_error else Res.string.ob_nickname_help))
                },
            )
        },
    )
}
