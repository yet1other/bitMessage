package com.yet1other.bit.ui.screens.live.menu.message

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
import com.yet1other.bit.feature.live.menu.message.MessageMenuComponent
import com.yet1other.bit.feature.live.menu.message.MessageMenuComponent.Action
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.ic_block
import com.yet1other.bit.resources.ic_content_copy
import com.yet1other.bit.resources.ic_lock
import com.yet1other.bit.resources.ic_reply
import com.yet1other.bit.resources.live_action_block
import com.yet1other.bit.resources.live_action_copy
import com.yet1other.bit.resources.live_action_message_privately
import com.yet1other.bit.resources.live_action_reply
import com.yet1other.bit.resources.live_menu_close
import com.yet1other.bit.resources.live_message_actions
import com.yet1other.bit.resources.live_nickname_with_suffix
import com.yet1other.bit.ui.screens.groupchat.component.GroupBubbleDefaults
import com.yet1other.bit.ui.screens.groupchat.component.MessageActionItem
import com.yet1other.bit.ui.screens.groupchat.component.MessageActionsOverlay
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The Live area message menu (Msgact-states, "Live area: Reply, Copy, Message privately, Block"): the scrim
 * ("Close message actions"), the lifted message ("Alex #B71C", text, time) and the actions the model holds; no
 * emoji row and no Delete, and Block is not in the error colour. Copy puts the text on the clipboard here, then
 * tells the component. Draw it over the whole screen ([modifier] fills it).
 */
@Composable
internal fun LiveMessageMenu(component: MessageMenuComponent, modifier: Modifier = Modifier) {
    val model by component.model.subscribeAsState()
    @Suppress("DEPRECATION") // LocalClipboard needs a platform ClipEntry; plain text is all Copy puts there.
    val clipboard = LocalClipboardManager.current
    val mine = model.from == null
    val suffix = model.fingerprintSuffix
    val from = model.from?.let { name ->
        if (suffix != null) stringResource(Res.string.live_nickname_with_suffix, name, suffix) else name
    }
    MessageActionsOverlay(
        onDismiss = component::onDismissed,
        dismissLabel = stringResource(Res.string.live_menu_close),
        menuLabel = stringResource(Res.string.live_message_actions),
        alignEnd = mine,
        modifier = modifier,
        bubble = { LiftedBubble(from = from, text = model.text, time = model.time, mine = mine) },
    ) {
        model.actions.forEach { action ->
            MessageActionItem(
                icon = action.icon,
                label = stringResource(action.label),
                onClick = {
                    if (action == Action.Copy) clipboard.setText(AnnotatedString(model.text))
                    component.onActionClicked(action)
                },
            )
        }
    }
}

/** The message as the menu lifts it: who (a peer's), the text and the time. Hidden from screen readers. */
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
        Action.Reply -> Res.string.live_action_reply
        Action.Copy -> Res.string.live_action_copy
        Action.MessagePrivately -> Res.string.live_action_message_privately
        Action.Block -> Res.string.live_action_block
    }

private val Action.icon: DrawableResource
    get() = when (this) {
        Action.Reply -> Res.drawable.ic_reply
        Action.Copy -> Res.drawable.ic_content_copy
        Action.MessagePrivately -> Res.drawable.ic_lock
        Action.Block -> Res.drawable.ic_block
    }
