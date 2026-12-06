package com.yet1other.bit.ui.screens.groupchat.page.members.dialog.rename

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.yet1other.bit.feature.groupchat.page.members.dialog.rename.RenameGroupComponent
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.common_cancel
import com.yet1other.bit.resources.group_counter_left
import com.yet1other.bit.resources.group_rename_help
import com.yet1other.bit.resources.group_rename_label
import com.yet1other.bit.resources.group_rename_save
import com.yet1other.bit.resources.group_rename_title
import org.jetbrains.compose.resources.stringResource

/**
 * "Rename group" (Groupmgmt-states, Limits): a filled "Group name" field, "Everyone in the group sees the new
 * name." and, from 80 % of 48 bytes, "N left"; Cancel / Save (Save off while [RenameGroupComponent.Model.canSave]
 * is false). The name stops at the limit in the component; the field takes focus when the dialog opens.
 */
@Composable
internal fun RenameGroupDialog(component: RenameGroupComponent) {
    val model by component.model.subscribeAsState()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = component::onCancelClicked,
        title = { Text(stringResource(Res.string.group_rename_title)) },
        text = {
            TextField(
                value = model.name,
                onValueChange = component::onNameChanged,
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                label = { Text(stringResource(Res.string.group_rename_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (model.canSave) component.onSaveClicked() }),
                supportingText = {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(Res.string.group_rename_help), modifier = Modifier.weight(1f))
                        model.counter?.let { left ->
                            Text(stringResource(Res.string.group_counter_left, left))
                        }
                    }
                },
            )
        },
        confirmButton = {
            TextButton(onClick = component::onSaveClicked, enabled = model.canSave) {
                Text(stringResource(Res.string.group_rename_save))
            }
        },
        dismissButton = {
            TextButton(onClick = component::onCancelClicked) { Text(stringResource(Res.string.common_cancel)) }
        },
    )
}
