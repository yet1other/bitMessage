package com.yet1other.bit.ui.screens.groupchat.menu.message

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.yet1other.bit.feature.groupchat.menu.message.MessageMenuComponent
import com.yet1other.bit.feature.groupchat.menu.message.MessageMenuComponent.Action
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.group_action_copy
import com.yet1other.bit.resources.group_action_delete
import com.yet1other.bit.resources.group_action_forward
import com.yet1other.bit.resources.group_action_info
import com.yet1other.bit.resources.group_action_reply
import com.yet1other.bit.resources.group_album_photos
import com.yet1other.bit.resources.group_menu_close
import com.yet1other.bit.resources.group_message_actions
import com.yet1other.bit.resources.ic_content_copy
import com.yet1other.bit.resources.ic_delete
import com.yet1other.bit.resources.ic_forward
import com.yet1other.bit.resources.ic_info
import com.yet1other.bit.resources.ic_reply
import com.yet1other.bit.ui.screens.groupchat.component.GroupBubbleDefaults
import com.yet1other.bit.ui.screens.groupchat.component.MessageActionItem
import com.yet1other.bit.ui.screens.groupchat.component.MessageActionsOverlay
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The group message menu (MsgMenu.dc.html, no emoji row in groups): the scrim ("Close message actions"), the lifted
 * message and Reply, Copy, Forward, Info, Delete on this phone (error colour). Copy puts the text on the
 * clipboard here, then tells the component. Draw it over the whole screen ([modifier] fills it).
 */
@Composable
internal fun GroupMessageMenu(component: MessageMenuComponent, modifier: Modifier = Modifier) {
    val model by component.model.subscribeAsState()
    @Suppress("DEPRECATION") // LocalClipboard needs a platform ClipEntry; plain text is all Copy puts there.
    val clipboard = LocalClipboardManager.current
    val mine = model.from == null
    val body = model.text ?: pluralStringResource(Res.plurals.group_album_photos, model.photos, model.photos)
    MessageActionsOverlay(
        onDismiss = component::onDismissed,
        dismissLabel = stringResource(Res.string.group_menu_close),
        menuLabel = stringResource(Res.string.group_message_actions),
        alignEnd = mine,
        modifier = modifier,
        bubble = {
            LiftedBubble(from = model.from, text = body, time = model.time, mine = mine)
        },
    ) {
        model.actions.forEach { action ->
            MessageActionItem(
                icon = action.icon,
                label = stringResource(action.label),
                destructive = action == Action.DeleteOnThisPhone,
                onClick = {
                    if (action == Action.Copy) model.text?.let { clipboard.setText(AnnotatedString(it)) }
                    component.onActionClicked(action)
                },
            )
        }
    }
}

/** The message as the menu lifts it: who (incoming), the text or "3 photos", and the time. Hidden from screen readers. */
@Composable
private fun LiftedBubble(from: String?, text: String, time: String, mine: Boolean) {
    Column(
        modifier = Modifier
            .widthIn(max = GroupBubbleDefaults.MaxWidth)
            .clip(GroupBubbleDefaults.shape(mine))
            .background(GroupBubbleDefaults.containerColor(mine))
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .clearAndSetSemantics { },
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        val content = GroupBubbleDefaults.contentColor(mine)
        if (from != null) Text(from, style = MaterialTheme.typography.titleSmall, color = content)
        Text(text, style = MaterialTheme.typography.bodyLarge, color = content)
        Text(time, style = MaterialTheme.typography.labelSmall, color = content, modifier = Modifier.align(Alignment.End))
    }
}

private val Action.label: StringResource
    get() = when (this) {
        Action.Reply -> Res.string.group_action_reply
        Action.Copy -> Res.string.group_action_copy
        Action.Forward -> Res.string.group_action_forward
        Action.Info -> Res.string.group_action_info
        Action.DeleteOnThisPhone -> Res.string.group_action_delete
    }

private val Action.icon: DrawableResource
    get() = when (this) {
        Action.Reply -> Res.drawable.ic_reply
        Action.Copy -> Res.drawable.ic_content_copy
        Action.Forward -> Res.drawable.ic_forward
        Action.Info -> Res.drawable.ic_info
        Action.DeleteOnThisPhone -> Res.drawable.ic_delete
    }
