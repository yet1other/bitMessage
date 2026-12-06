package com.yet1other.bit.ui.screens.tab.people.page.newchat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.yet1other.bit.feature.tab.people.page.newchat.NewChatComponent
import com.yet1other.bit.feature.tab.people.page.newchat.PreviewNewChatComponent
import com.yet1other.bit.resources.AppTheme
import com.yet1other.bit.resources.AppTokens
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.common_close
import com.yet1other.bit.resources.ic_close
import com.yet1other.bit.resources.ic_group_add
import com.yet1other.bit.resources.ic_qr_code_scanner
import com.yet1other.bit.resources.ic_radar
import com.yet1other.bit.resources.people_new_chat_no_one
import com.yet1other.bit.resources.people_new_chat_search
import com.yet1other.bit.resources.people_new_chat_title
import com.yet1other.bit.resources.people_new_group
import com.yet1other.bit.resources.people_no_results
import com.yet1other.bit.resources.people_open_chat
import com.yet1other.bit.resources.people_scan_body
import com.yet1other.bit.resources.people_scan_qr
import com.yet1other.bit.ui.common.AppSearchBar
import com.yet1other.bit.ui.common.AppSearchBarDefaults
import com.yet1other.bit.ui.common.CircleIconButton
import com.yet1other.bit.ui.common.isLargeText
import com.yet1other.bit.ui.screens.tab.chats.component.rowAnimation
import com.yet1other.bit.ui.screens.tab.people.InAreaHeader
import com.yet1other.bit.ui.screens.tab.people.PeopleNote
import com.yet1other.bit.ui.screens.tab.people.component.PersonRow
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * C8 New chat, a full-screen page: Close and the title, "Search people in this area", the New group and Scan QR
 * code rows (each only when the Model offers it) and "In this area now · 4". A person opens the chat. With no one
 * in the area the section keeps its title and says a QR code still works.
 */
@Composable
fun NewChatContent(
    component: NewChatComponent,
    modifier: Modifier = Modifier,
) {
    val model by component.model.subscribeAsState()
    val colors = MaterialTheme.colorScheme
    Column(
        modifier
            .fillMaxSize()
            .background(colors.surface)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        PageBar(title = stringResource(Res.string.people_new_chat_title), onClose = component::onCloseClicked)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = AppTokens.Spacing.space200),
        ) {
            item(key = "search", contentType = "search") {
                AppSearchBar(
                    query = model.query,
                    onQueryChange = component::onSearchChanged,
                    placeholder = stringResource(Res.string.people_new_chat_search),
                    modifier = Modifier.fillMaxWidth().padding(AppSearchBarDefaults.OuterPadding),
                )
            }
            if (model.canCreateGroup) {
                item(key = "group", contentType = "action") {
                    ActionRow(
                        icon = Res.drawable.ic_group_add,
                        title = stringResource(Res.string.people_new_group),
                        onClick = component::onNewGroupClicked,
                    )
                }
            }
            if (model.canScanQrCode) {
                item(key = "scan", contentType = "action") {
                    ActionRow(
                        icon = Res.drawable.ic_qr_code_scanner,
                        title = stringResource(Res.string.people_scan_qr),
                        body = stringResource(Res.string.people_scan_body),
                        onClick = component::onScanQrCodeClicked,
                    )
                }
            }
            item(key = "header", contentType = "header") {
                InAreaHeader(model.people.size)
            }
            if (model.people.isEmpty()) {
                item(key = "note", contentType = "note") {
                    if (model.query.isBlank()) {
                        PeopleNote(stringResource(Res.string.people_new_chat_no_one), icon = Res.drawable.ic_radar)
                    } else {
                        PeopleNote(stringResource(Res.string.people_no_results, model.query.trim()), icon = null)
                    }
                }
            }
            items(model.people, key = { "p-${it.chat.value}" }, contentType = { "person" }) { person ->
                PersonRow(
                    person = person,
                    onClick = { component.onPersonClicked(person.chat) },
                    modifier = rowAnimation(),
                    onClickLabel = stringResource(Res.string.people_open_chat),
                )
            }
            item(key = "bottom", contentType = "inset") {
                Box(Modifier.windowInsetsBottomHeight(WindowInsets.safeDrawing))
            }
        }
    }
}

/**
 * The 64 dp bar of a full-screen page: the tonal Close button, the title (a heading) and an optional [action]
 * (New group's Create). Shared by New chat and New group.
 */
@Composable
internal fun PageBar(
    title: String,
    onClose: () -> Unit,
    action: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = AppTokens.Spacing.space800)
            .padding(start = AppTokens.Spacing.space50, end = AppTokens.Spacing.space200),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppTokens.Spacing.space50),
    ) {
        CircleIconButton(
            painter = painterResource(Res.drawable.ic_close),
            contentDescription = stringResource(Res.string.common_close),
            onClick = onClose,
            elevated = false,
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = if (isLargeText) 2 else 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        action?.invoke()
    }
}

/** New chat's New group and Scan QR code rows: 56 dp, the icon on a 40 dp primary-container circle. */
@Composable
private fun ActionRow(
    icon: DrawableResource,
    title: String,
    onClick: () -> Unit,
    body: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = AppTokens.Spacing.space700)
            .padding(horizontal = AppTokens.Spacing.space200, vertical = AppTokens.Spacing.space100),
        horizontalArrangement = Arrangement.spacedBy(AppTokens.Spacing.space200),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(AppTokens.Spacing.space500)
                .background(colors.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = colors.onPrimaryContainer,
                modifier = Modifier.size(AppTokens.Size.icon),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
            if (body != null) {
                Text(text = body, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
        }
    }
}

@Preview
@Composable
private fun NewChatLightPreview() {
    AppTheme(darkTheme = false) { NewChatContent(PreviewNewChatComponent()) }
}

@Preview
@Composable
private fun NewChatDarkPreview() {
    AppTheme(darkTheme = true) { NewChatContent(PreviewNewChatComponent()) }
}

@Preview
@Composable
private fun NewChatNoPeersPreview() {
    AppTheme(darkTheme = false) { NewChatContent(PreviewNewChatComponent(noPeers = true)) }
}

@Preview
@Composable
private fun NewChatNoPeersDarkPreview() {
    AppTheme(darkTheme = true) { NewChatContent(PreviewNewChatComponent(noPeers = true)) }
}
