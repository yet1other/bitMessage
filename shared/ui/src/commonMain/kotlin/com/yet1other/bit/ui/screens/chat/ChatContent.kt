package com.yet1other.bit.ui.screens.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.yet1other.bit.feature.chat.ChatComponent
import com.yet1other.bit.feature.chat.PreviewChatComponent
import com.yet1other.bit.resources.AppTheme
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.action_back
import com.yet1other.bit.resources.action_send
import com.yet1other.bit.resources.chat_empty
import com.yet1other.bit.resources.chat_empty_body
import com.yet1other.bit.resources.chat_empty_nearby
import com.yet1other.bit.resources.chat_encrypted
import com.yet1other.bit.resources.ic_bluetooth
import com.yet1other.bit.resources.ic_reach_nearby
import com.yet1other.bit.resources.ic_reach_out_of_range
import com.yet1other.bit.resources.transport_ble
import com.yet1other.bit.resources.ic_lock
import com.yet1other.bit.resources.composer_hint
import com.yet1other.bit.resources.ic_arrow_back
import com.yet1other.bit.resources.ic_send
import com.yet1other.bit.resources.peer_name
import com.yet1other.bit.resources.reach_nearby
import com.yet1other.bit.resources.reach_not_nearby
import com.yet1other.bit.ui.common.DeliveryStatusIcon
import com.yet1other.bit.ui.common.label
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** [showBack]: false when the chat is shown next to the list, which stays reachable. */
@Composable
fun ChatContent(component: ChatComponent, modifier: Modifier = Modifier, showBack: Boolean = true) {
    val model by component.model.subscribeAsState()

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    if (showBack) {
                        IconButton(onClick = component::onBackClicked) {
                            Icon(painterResource(Res.drawable.ic_arrow_back), contentDescription = stringResource(Res.string.action_back))
                        }
                    }
                },
                title = {
                    Column {
                        Text(stringResource(Res.string.peer_name, model.peerCode))
                        HeaderSubtitle(model.nearby)
                    }
                },
            )
        },
        bottomBar = {
            Composer(
                text = model.text,
                canSend = model.canSend,
                onTextChanged = component::onTextChanged,
                onSend = component::onSendClicked,
            )
        },
    ) { padding ->
        if (model.messages.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 32.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val name = stringResource(Res.string.peer_name, model.peerCode)
                Icon(painterResource(Res.drawable.ic_lock), null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(Res.string.chat_empty), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(Res.string.chat_empty_body, name) +
                        if (model.nearby) " " + stringResource(Res.string.chat_empty_nearby, name) else "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            // Newest at the bottom; reverse layout keeps it in view as messages arrive.
            val reversed = remember(model.messages) { model.messages.asReversed() }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                reverseLayout = true,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(
                    start = 12.dp,
                    end = 12.dp,
                    top = padding.calculateTopPadding() + 8.dp,
                    bottom = padding.calculateBottomPadding() + 8.dp,
                ),
            ) {
                items(reversed, key = { it.key.value }) { message -> Bubble(message) }
            }
        }
    }
}

/**
 * The C3 header line (Chat.dc.html): reach icon and text, the transport while reachable, and the lock, which
 * shows the chat kind (a private chat is always end-to-end encrypted), not the session state.
 */
@Composable
private fun HeaderSubtitle(nearby: Boolean) {
    val reach = stringResource(if (nearby) Res.string.reach_nearby else Res.string.reach_not_nearby)
    val transport = stringResource(Res.string.transport_ble)
    val encrypted = stringResource(Res.string.chat_encrypted)
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier.semantics(mergeDescendants = true) {
            contentDescription = listOfNotNull(reach, transport.takeIf { nearby }, encrypted).joinToString(". ")
        },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val small = Modifier.size(16.dp)
        Icon(painterResource(if (nearby) Res.drawable.ic_reach_nearby else Res.drawable.ic_reach_out_of_range), null, small, tint = tint)
        Text(reach, style = MaterialTheme.typography.labelMedium, color = tint)
        if (nearby) {
            Text("·", style = MaterialTheme.typography.labelMedium, color = tint)
            Icon(painterResource(Res.drawable.ic_bluetooth), null, small, tint = tint)
        }
        Text("·", style = MaterialTheme.typography.labelMedium, color = tint)
        Icon(painterResource(Res.drawable.ic_lock), null, small, tint = tint)
    }
}

@Composable
private fun Bubble(message: ChatComponent.Message) {
    val statusLabel = message.status?.let { stringResource(it.label()) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.mine) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 300.dp)
                .semantics(mergeDescendants = true) {
                    if (statusLabel != null) contentDescription = "${message.text}, ${message.time}, $statusLabel"
                },
            shape = RoundedCornerShape(18.dp),
            color = if (message.mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
            contentColor = if (message.mine) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        ) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text(message.text, style = MaterialTheme.typography.bodyLarge)
                Row(
                    modifier = Modifier.align(Alignment.End).padding(top = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(message.time, style = MaterialTheme.typography.labelSmall)
                    message.status?.let { status ->
                        DeliveryStatusIcon(status, size = 14.dp)
                        Text(stringResource(status.label()), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun Composer(text: String, canSend: Boolean, onTextChanged: (String) -> Unit, onSend: () -> Unit) {
    Surface(tonalElevation = 2.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            OutlinedTextField(
                value = text,
                onValueChange = onTextChanged,
                placeholder = { Text(stringResource(Res.string.composer_hint)) },
                maxLines = 5,
                modifier = Modifier.weight(1f),
            )
            FilledIconButton(onClick = onSend, enabled = canSend, modifier = Modifier.padding(bottom = 4.dp)) {
                Icon(painterResource(Res.drawable.ic_send), contentDescription = stringResource(Res.string.action_send))
            }
        }
    }
}

@Preview
@Composable
private fun ChatContentPreview() {
    AppTheme {
        ChatContent(PreviewChatComponent())
    }
}
