package com.yet1other.bit.ui.screens.groupchat.dialog.leave

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.tooling.preview.Preview
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.yet1other.bit.feature.groupchat.dialog.leave.LeaveGroupComponent
import com.yet1other.bit.feature.groupchat.dialog.leave.PreviewLeaveGroupComponent
import com.yet1other.bit.resources.AppTheme
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.group_leave_body
import com.yet1other.bit.resources.group_leave_confirm
import com.yet1other.bit.resources.group_leave_title
import com.yet1other.bit.resources.ic_logout
import com.yet1other.bit.ui.common.ConfirmDialog
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** "Leave Camp B?" (Groupmgmt-states): logout icon, what leaving means, Cancel / Leave (error colour). */
@Composable
internal fun LeaveGroupDialog(component: LeaveGroupComponent) {
    val model by component.model.subscribeAsState()
    ConfirmDialog(
        title = stringResource(Res.string.group_leave_title, model.groupName),
        text = stringResource(Res.string.group_leave_body),
        icon = painterResource(Res.drawable.ic_logout),
        confirmLabel = stringResource(Res.string.group_leave_confirm),
        onConfirm = component::onLeaveClicked,
        onDismissRequest = component::onCancelClicked,
        destructive = true,
    )
}

@Preview
@Composable
private fun LeaveGroupLightPreview() {
    AppTheme(darkTheme = false) { LeaveGroupDialog(PreviewLeaveGroupComponent()) }
}

@Preview
@Composable
private fun LeaveGroupDarkPreview() {
    AppTheme(darkTheme = true) { LeaveGroupDialog(PreviewLeaveGroupComponent()) }
}
