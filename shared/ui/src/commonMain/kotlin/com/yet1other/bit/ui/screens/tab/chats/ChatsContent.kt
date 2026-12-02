package com.yet1other.bit.ui.screens.tab.chats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.feature.tab.chats.ChatsComponent
import com.yet1other.bit.feature.tab.chats.PreviewChatsComponent
import com.yet1other.bit.resources.AppTheme
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.home_empty_body
import com.yet1other.bit.resources.home_empty_title
import com.yet1other.bit.resources.peer_name
import com.yet1other.bit.resources.reach_nearby
import com.yet1other.bit.resources.you_prefix
import com.yet1other.bit.ui.common.DeliveryStatusIcon
import org.jetbrains.compose.resources.stringResource

/**
 * C2 Chats list. [selected]: the chat open next to the list (two panes), marked.
 */
@Composable
fun ChatsContent(
    component: ChatsComponent,
    modifier: Modifier = Modifier,
    selected: ChatId? = null,
) {
    val model by component.model.subscribeAsState()

    Scaffold(
        modifier = modifier,
    ) { padding ->
        if (model.rows.isEmpty()) {
            EmptyHome(Modifier.padding(padding))
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding()),
            ) {
                items(model.rows, key = { it.id.value }) { row ->
                    ChatRow(row, selected = row.id == selected, onClick = { component.onChatClicked(row.id) })
                    HorizontalDivider(Modifier.padding(start = 72.dp))
                }
            }
        }
    }
}

@Composable
private fun ChatRow(row: ChatsComponent.Row, selected: Boolean, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.selectable(selected = selected, onClick = onClick),
        colors = if (selected) {
            ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
        } else {
            ListItemDefaults.colors()
        },
        leadingContent = { PeerAvatar(row.peerCode) },
        overlineContent = if (row.nearby) {
            { Text(stringResource(Res.string.reach_nearby), color = MaterialTheme.colorScheme.primary) }
        } else {
            null
        },
        headlineContent = { Text(stringResource(Res.string.peer_name, row.peerCode)) },
        supportingContent = row.preview?.let { preview ->
            {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    row.status?.let { DeliveryStatusIcon(it, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Text(
                        text = if (row.previewMine) stringResource(Res.string.you_prefix, preview) else preview,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        trailingContent = { Text(row.time, style = MaterialTheme.typography.labelMedium) },
    )
}

/** Initials from the peer code until avatars and nicknames arrive (M3, ADR-016). */
@Composable
internal fun PeerAvatar(peerCode: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.size(40.dp),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(peerCode.take(2), style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
private fun EmptyHome(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(Res.string.home_empty_title), style = MaterialTheme.typography.titleMedium)
        Text(
            text = stringResource(Res.string.home_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Preview
@Composable
private fun ChatsContentPreview() {
    AppTheme {
        ChatsContent(PreviewChatsComponent())
    }
}

@Preview
@Composable
private fun ChatsContentEmptyPreview() {
    AppTheme {
        ChatsContent(PreviewChatsComponent(rows = emptyList()))
    }
}
