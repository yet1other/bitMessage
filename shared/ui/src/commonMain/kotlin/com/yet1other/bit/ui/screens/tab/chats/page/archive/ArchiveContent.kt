package com.yet1other.bit.ui.screens.tab.chats.page.archive

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.feature.tab.chats.ChatsComponent
import com.yet1other.bit.feature.tab.chats.page.archive.ArchiveComponent
import com.yet1other.bit.feature.tab.chats.page.archive.PreviewArchiveComponent
import com.yet1other.bit.resources.AppTheme
import com.yet1other.bit.resources.AppTokens
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.home_action_delete
import com.yet1other.bit.resources.home_action_mute
import com.yet1other.bit.resources.home_action_open
import com.yet1other.bit.resources.home_action_unarchive
import com.yet1other.bit.resources.home_action_unmute
import com.yet1other.bit.resources.home_archive_back
import com.yet1other.bit.resources.home_archive_note
import com.yet1other.bit.resources.home_archived
import com.yet1other.bit.resources.ic_arrow_back
import com.yet1other.bit.resources.ic_unarchive
import com.yet1other.bit.ui.screens.tab.chats.component.ChatRow
import com.yet1other.bit.ui.screens.tab.chats.component.SwipeAction
import com.yet1other.bit.ui.screens.tab.chats.component.rowAnimation
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * The Archived page over Home: Back, the title, the note and the archived rows, drawn like Home rows. Swipe right
 * unarchives when the Model allows it; Unarchive, Mute and Delete are custom actions. [selected] marks the chat
 * open in the other pane.
 */
@Composable
fun ArchiveContent(
    component: ArchiveComponent,
    modifier: Modifier = Modifier,
    selected: ChatId? = null,
) {
    val model by component.model.subscribeAsState()
    val colors = MaterialTheme.colorScheme
    Column(
        modifier
            .fillMaxSize()
            .background(colors.surface)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = AppTokens.Spacing.space800)
                .padding(horizontal = AppTokens.Spacing.space50),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppTokens.Spacing.space50),
        ) {
            IconButton(onClick = component::onBackClicked) {
                Icon(
                    painter = painterResource(Res.drawable.ic_arrow_back),
                    contentDescription = stringResource(Res.string.home_archive_back),
                )
            }
            Text(
                text = stringResource(Res.string.home_archived),
                style = MaterialTheme.typography.titleLarge,
                color = colors.onSurface,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = AppTokens.Spacing.space200),
        ) {
            item(key = "note", contentType = "note") {
                Text(
                    text = stringResource(Res.string.home_archive_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(
                        horizontal = AppTokens.Spacing.space200,
                        vertical = AppTokens.Spacing.space100,
                    ),
                )
            }
            items(model.rows, key = { "r-${it.id.value}" }, contentType = { "row" }) { row ->
                ArchiveRow(
                    row = row,
                    actions = model.actions,
                    highlighted = row.id == selected,
                    onClick = { component.onChatClicked(row.id) },
                    onAction = { component.onChatAction(row.id, it) },
                    modifier = rowAnimation(),
                )
            }
            item(key = "bottom", contentType = "inset") {
                Box(Modifier.windowInsetsBottomHeight(WindowInsets.safeDrawing))
            }
        }
    }
}

@Composable
private fun ArchiveRow(
    row: ChatsComponent.Row,
    actions: Set<ArchiveComponent.Action>,
    highlighted: Boolean,
    onClick: () -> Unit,
    onAction: (ArchiveComponent.Action) -> Unit,
    modifier: Modifier = Modifier,
) {
    val unarchive = stringResource(Res.string.home_action_unarchive)
    val labels = ArchiveComponent.Action.entries.associateWith { action ->
        when (action) {
            ArchiveComponent.Action.Unarchive -> unarchive
            ArchiveComponent.Action.Mute ->
                stringResource(if (row.muted) Res.string.home_action_unmute else Res.string.home_action_mute)
            ArchiveComponent.Action.Delete -> stringResource(Res.string.home_action_delete)
        }
    }
    ChatRow(
        row = row,
        onClick = onClick,
        modifier = modifier,
        onClickLabel = stringResource(Res.string.home_action_open),
        highlighted = highlighted,
        swipeRight = if (ArchiveComponent.Action.Unarchive in actions) {
            SwipeAction(Res.drawable.ic_unarchive, unarchive) { onAction(ArchiveComponent.Action.Unarchive) }
        } else {
            null
        },
        customActions = ArchiveComponent.Action.entries.filter { it in actions }.map { action ->
            CustomAccessibilityAction(labels.getValue(action)) {
                onAction(action)
                true
            }
        },
    )
}

@Preview
@Composable
private fun ArchiveLightPreview() {
    AppTheme(darkTheme = false) { ArchiveContent(PreviewArchiveComponent()) }
}

@Preview
@Composable
private fun ArchiveDarkPreview() {
    AppTheme(darkTheme = true) { ArchiveContent(PreviewArchiveComponent()) }
}
