package com.yet1other.bit.ui.screens.groupchat.page.members.dialog.remove

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.tooling.preview.Preview
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.yet1other.bit.feature.groupchat.page.members.dialog.remove.PreviewRemoveMemberComponent
import com.yet1other.bit.feature.groupchat.page.members.dialog.remove.RemoveMemberComponent
import com.yet1other.bit.resources.AppTheme
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.group_remove_body
import com.yet1other.bit.resources.group_remove_confirm
import com.yet1other.bit.resources.group_remove_title
import com.yet1other.bit.resources.ic_person_remove
import com.yet1other.bit.ui.common.ConfirmDialog
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * "Remove Giorgi from Camp B?" (Groupmgmt-states, "Remove: the key changes"): person_remove icon, what removal means
 * for the group key, Cancel / Remove in the error colour.
 */
@Composable
internal fun RemoveMemberDialog(component: RemoveMemberComponent) {
    val model by component.model.subscribeAsState()
    ConfirmDialog(
        title = stringResource(Res.string.group_remove_title, model.memberName, model.groupName),
        text = stringResource(Res.string.group_remove_body, model.memberName),
        icon = painterResource(Res.drawable.ic_person_remove),
        confirmLabel = stringResource(Res.string.group_remove_confirm),
        onConfirm = component::onRemoveClicked,
        onDismissRequest = component::onCancelClicked,
        destructive = true,
    )
}

@Preview
@Composable
private fun RemoveMemberLightPreview() {
    AppTheme(darkTheme = false) { RemoveMemberDialog(PreviewRemoveMemberComponent()) }
}

@Preview
@Composable
private fun RemoveMemberDarkPreview() {
    AppTheme(darkTheme = true) { RemoveMemberDialog(PreviewRemoveMemberComponent()) }
}
