package com.yet1other.bit.ui.screens.live.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yet1other.bit.domain.chat.MessageKey
import com.yet1other.bit.feature.live.LiveComponent.Author
import com.yet1other.bit.feature.live.LiveComponent.LiveEvent
import com.yet1other.bit.feature.live.LiveComponent.Message
import com.yet1other.bit.feature.live.LiveComponent.Quote
import com.yet1other.bit.resources.AppTokens
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.ic_link_off
import com.yet1other.bit.resources.ic_radar
import com.yet1other.bit.resources.ic_route
import com.yet1other.bit.resources.ic_verified
import com.yet1other.bit.resources.live_event_hops
import com.yet1other.bit.resources.live_event_joined
import com.yet1other.bit.resources.live_event_you_left
import com.yet1other.bit.resources.live_message_actions
import com.yet1other.bit.resources.live_message_incoming_description
import com.yet1other.bit.resources.live_message_own_description
import com.yet1other.bit.resources.live_message_reply
import com.yet1other.bit.resources.live_message_sent
import com.yet1other.bit.resources.live_nickname_fingerprint
import com.yet1other.bit.resources.live_nickname_options
import com.yet1other.bit.resources.live_nickname_verified
import com.yet1other.bit.resources.live_quote_description
import com.yet1other.bit.resources.live_you
import com.yet1other.bit.ui.common.focusRing
import com.yet1other.bit.ui.screens.groupchat.component.GroupBubbleDefaults
import com.yet1other.bit.ui.screens.groupchat.component.IncomingBubble
import com.yet1other.bit.ui.screens.groupchat.component.OwnBubble
import com.yet1other.bit.ui.screens.groupchat.component.QuoteBlock
import com.yet1other.bit.ui.screens.groupchat.component.SmallIdentityAvatar
import com.yet1other.bit.ui.screens.groupchat.component.SwipeToReply
import com.yet1other.bit.ui.screens.groupchat.component.SystemLine
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * One row of the Live area (Live.dc.html): a peer's message (the nickname button, then the bubble), your own
 * ("14:13 · Sent", no delivery status: a Live message is a broadcast) or a system line. Bubbles swipe to reply and
 * open the message menu on a long press; [nicknameMenu] is drawn anchored at this message's nickname.
 */
@Composable
internal fun LiveMessageItem(
    message: Message,
    onNicknameClicked: (MessageKey) -> Unit,
    onLongPressed: (MessageKey) -> Unit,
    onSwipedToReply: (MessageKey) -> Unit,
    modifier: Modifier = Modifier,
    nicknameMenu: (@Composable () -> Unit)? = null,
) {
    when (message) {
        is Message.Incoming -> IncomingMessage(message, onNicknameClicked, onLongPressed, onSwipedToReply, nicknameMenu, modifier)
        is Message.Outgoing -> OutgoingMessage(message, onLongPressed, onSwipedToReply, modifier)
        is Message.Event -> SystemLine(
            icon = liveEventIcon(message.event),
            text = liveEventText(message.event),
            modifier = modifier.padding(top = GroupBubbleDefaults.Gap),
        )
    }
}

@Composable
private fun IncomingMessage(
    message: Message.Incoming,
    onNicknameClicked: (MessageKey) -> Unit,
    onLongPressed: (MessageKey) -> Unit,
    onSwipedToReply: (MessageKey) -> Unit,
    nicknameMenu: (@Composable () -> Unit)?,
    modifier: Modifier,
) {
    val quote = message.quote
    val base = stringResource(Res.string.live_message_incoming_description, message.text, message.time)
    val description = quote?.let { "$base. ${quoteDescription(it)}" } ?: base
    val you = stringResource(Res.string.live_you)
    val labels = rememberGestureLabels()
    Column(
        modifier = modifier.fillMaxWidth().padding(top = GroupBubbleDefaults.Gap),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box {
            NicknameButton(message.author, message.time, onClick = { onNicknameClicked(message.key) })
            nicknameMenu?.invoke()
        }
        SwipeToReply(onReply = { onSwipedToReply(message.key) }) {
            Column(
                modifier = Modifier.messageGestures(message.key, description, labels, onLongPressed, onSwipedToReply),
                verticalArrangement = Arrangement.spacedBy(GroupBubbleDefaults.RunGap),
            ) {
                if (quote != null) QuoteBlock(from = quote.from ?: you, text = quote.text)
                IncomingBubble(message.text, joinNext = false)
            }
        }
    }
}

@Composable
private fun OutgoingMessage(
    message: Message.Outgoing,
    onLongPressed: (MessageKey) -> Unit,
    onSwipedToReply: (MessageKey) -> Unit,
    modifier: Modifier,
) {
    val quote = message.quote
    val base = stringResource(Res.string.live_message_own_description, message.text, message.time)
    val description = quote?.let { "$base. ${quoteDescription(it)}" } ?: base
    val you = stringResource(Res.string.live_you)
    val labels = rememberGestureLabels()
    Column(
        modifier = modifier.fillMaxWidth().padding(top = GroupBubbleDefaults.Gap),
        horizontalAlignment = Alignment.End,
    ) {
        SwipeToReply(onReply = { onSwipedToReply(message.key) }) {
            Column(
                modifier = Modifier.messageGestures(message.key, description, labels, onLongPressed, onSwipedToReply),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (quote != null) QuoteBlock(from = quote.from ?: you, text = quote.text)
                OwnBubble(text = message.text, meta = stringResource(Res.string.live_message_sent, message.time))
            }
        }
    }
}

/**
 * The nickname above a peer's bubble: a 48 dp high button with the 24 dp avatar, the nickname (title-small),
 * the verified icon, the "#B71C" suffix (mono label-medium) and the time. Read as "Alex, fingerprint starts
 * B71C" with "Open options"; the time is read with the bubble.
 */
@Composable
private fun NicknameButton(author: Author, time: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val shape = RoundedCornerShape(AppTokens.Corner.small)
    val description = nicknameDescription(author)
    val optionsLabel = stringResource(Res.string.live_nickname_options)
    Row(
        modifier = Modifier
            // The visible avatar lines up with the bubble; the 4 dp padding is touch area.
            .offset(x = (-4).dp)
            .heightIn(min = AppTokens.Size.touchTarget)
            .focusRing(focused, shape, colors.primary)
            .clip(shape)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                onClick(label = optionsLabel) {
                    onClick()
                    true
                }
            }
            .clickable(interactionSource = interactions, indication = ripple(), onClick = onClick)
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SmallIdentityAvatar(author.initial, author.colorIndex)
        Text(
            text = author.nickname,
            style = MaterialTheme.typography.titleSmall,
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (author.verified) {
            Icon(
                painter = painterResource(Res.drawable.ic_verified),
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(AppTokens.Size.iconMedium),
            )
        }
        author.fingerprintSuffix?.let { suffix ->
            Text(
                text = suffix,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                color = colors.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Text(time, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 1)
    }
}

/** "Alex, fingerprint starts B71C" / "Nino, verified". */
@Composable
internal fun nicknameDescription(author: Author): String {
    val name = if (author.verified) {
        stringResource(Res.string.live_nickname_verified, author.nickname)
    } else {
        author.nickname
    }
    val suffix = author.fingerprintSuffix
    return if (suffix != null) {
        stringResource(Res.string.live_nickname_fingerprint, name, suffix.removePrefix("#"))
    } else {
        name
    }
}

@Composable
private fun quoteDescription(quote: Quote): String =
    stringResource(Res.string.live_quote_description, quote.from ?: stringResource(Res.string.live_you), quote.text)

/** What a bubble's gestures need: the haptic and the screen reader labels. */
private class GestureLabels(val haptics: HapticFeedback, val reply: String, val actions: String)

@Composable
private fun rememberGestureLabels(): GestureLabels {
    val haptics = LocalHapticFeedback.current
    val reply = stringResource(Res.string.live_message_reply)
    val actions = stringResource(Res.string.live_message_actions)
    return remember(haptics, reply, actions) { GestureLabels(haptics, reply, actions) }
}

/**
 * Tap opens the message menu, as in the 1:1 chat and Telegram; long press with a haptic does too, since Live has
 * no selection mode. Screen readers get [description], Reply and the actions.
 */
private fun Modifier.messageGestures(
    key: MessageKey,
    description: String,
    labels: GestureLabels,
    onLongPressed: (MessageKey) -> Unit,
    onSwipedToReply: (MessageKey) -> Unit,
): Modifier = this
    .pointerInput(key) {
        detectTapGestures(
            onTap = { onLongPressed(key) },
            onLongPress = {
                labels.haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onLongPressed(key)
            },
        )
    }
    .clearAndSetSemantics {
        contentDescription = description
        customActions = listOf(CustomAccessibilityAction(labels.reply) { onSwipedToReply(key); true })
        onClick(label = labels.actions) {
            onLongPressed(key)
            true
        }
        onLongClick(label = labels.actions) {
            onLongPressed(key)
            true
        }
    }

@Composable
private fun liveEventText(event: LiveEvent): String = when (event) {
    is LiveEvent.Joined -> stringResource(Res.string.live_event_joined, event.nickname)
    is LiveEvent.HopsAway -> pluralStringResource(Res.plurals.live_event_hops, event.hops, event.nickname, event.hops)
    is LiveEvent.YouLeft -> stringResource(Res.string.live_event_you_left, event.time)
}

private fun liveEventIcon(event: LiveEvent): DrawableResource = when (event) {
    is LiveEvent.Joined -> Res.drawable.ic_radar
    is LiveEvent.HopsAway -> Res.drawable.ic_route
    is LiveEvent.YouLeft -> Res.drawable.ic_link_off
}
