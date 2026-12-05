package com.yet1other.bit.ui.screens.groupchat.page.members.sheet.member

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.yet1other.bit.feature.groupchat.page.members.sheet.member.MemberSheetComponent
import com.yet1other.bit.feature.groupchat.page.members.sheet.member.MemberSheetComponent.Action
import com.yet1other.bit.feature.groupchat.page.members.sheet.member.PreviewMemberSheetComponent
import com.yet1other.bit.resources.AppTheme
import com.yet1other.bit.resources.AppTokens
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.group_sheet_message
import com.yet1other.bit.resources.group_sheet_not_verified
import com.yet1other.bit.resources.group_sheet_profile
import com.yet1other.bit.resources.group_sheet_remove
import com.yet1other.bit.resources.group_sheet_status
import com.yet1other.bit.resources.group_sheet_verified
import com.yet1other.bit.resources.ic_chat
import com.yet1other.bit.resources.ic_person
import com.yet1other.bit.resources.ic_person_remove
import com.yet1other.bit.ui.common.AppModalBottomSheet
import com.yet1other.bit.ui.common.AvatarSize
import com.yet1other.bit.ui.common.IdentityAvatar
import com.yet1other.bit.ui.screens.groupchat.page.members.memberReachText
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * The member sheet (Groupmgmt-states): 40 dp avatar, the name (title-large) and "Via 2 hops · Not verified", then
 * Message privately, View profile and Remove from group (error colour) as 56 dp rows.
 */
@Composable
internal fun MemberSheet(component: MemberSheetComponent) {
    AppModalBottomSheet(onDismissRequest = component::onDismissed) {
        MemberSheetBody(component)
    }
}

@Composable
private fun MemberSheetBody(component: MemberSheetComponent) {
    val model by component.model.subscribeAsState()
    val colors = MaterialTheme.colorScheme
    val status = stringResource(
        Res.string.group_sheet_status,
        memberReachText(model.reach),
        stringResource(if (model.verified) Res.string.group_sheet_verified else Res.string.group_sheet_not_verified),
    )
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IdentityAvatar(initial = model.initial, colorIndex = model.colorIndex, size = AvatarSize.Medium)
            Column(Modifier.weight(1f)) {
                Text(model.name, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                Text(status, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
        }
        model.actions.forEach { action ->
            val destructive = action == Action.Remove
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button) { component.onActionClicked(action) }
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(action.icon),
                    contentDescription = null,
                    tint = if (destructive) colors.error else colors.onSurfaceVariant,
                    modifier = Modifier.size(AppTokens.Size.icon),
                )
                Text(
                    text = stringResource(action.label),
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (destructive) colors.error else colors.onSurface,
                )
            }
        }
        Spacer(Modifier.size(16.dp))
    }
}

private val Action.label: StringResource
    get() = when (this) {
        Action.MessagePrivately -> Res.string.group_sheet_message
        Action.ViewProfile -> Res.string.group_sheet_profile
        Action.Remove -> Res.string.group_sheet_remove
    }

private val Action.icon: DrawableResource
    get() = when (this) {
        Action.MessagePrivately -> Res.drawable.ic_chat
        Action.ViewProfile -> Res.drawable.ic_person
        Action.Remove -> Res.drawable.ic_person_remove
    }

// The sheet's body: a modal sheet does not draw in a static preview.
@Preview
@Composable
private fun MemberSheetPreview() {
    AppTheme(darkTheme = false) { Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) { MemberSheetBody(PreviewMemberSheetComponent()) } }
}

@Preview
@Composable
private fun MemberSheetDarkPreview() {
    AppTheme(darkTheme = true) { Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) { MemberSheetBody(PreviewMemberSheetComponent()) } }
}
