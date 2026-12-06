package com.yet1other.bit.ui.screens.tab.settings.page.privacy.dialog.blocked

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.yet1other.bit.feature.tab.settings.page.PeerItem
import com.yet1other.bit.feature.tab.settings.page.privacy.dialog.blocked.BlockedPeersComponent
import com.yet1other.bit.feature.tab.settings.page.privacy.dialog.blocked.PreviewBlockedPeersComponent
import com.yet1other.bit.resources.AppTheme
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.settings_blocked
import com.yet1other.bit.resources.settings_blocked_body
import com.yet1other.bit.resources.settings_blocked_empty
import com.yet1other.bit.resources.settings_blocked_since
import com.yet1other.bit.resources.settings_done
import com.yet1other.bit.resources.settings_unblock
import com.yet1other.bit.resources.settings_unblock_label
import com.yet1other.bit.ui.common.AvatarSize
import com.yet1other.bit.ui.common.IdentityAvatar
import com.yet1other.bit.ui.screens.tab.settings.component.settingsButtonShapes
import com.yet1other.bit.ui.screens.tab.settings.component.settingsDate
import org.jetbrains.compose.resources.stringResource

/**
 * The Blocked peers dialog: "Blocked peers cannot send you messages.", each peer with the date and Unblock
 * ("Unblock Alex" for screen readers), "No blocked peers." when empty, and Done. A tap outside or Back is Done.
 */
@Composable
internal fun BlockedPeersDialog(component: BlockedPeersComponent, modifier: Modifier = Modifier) {
    val model by component.model.subscribeAsState()

    AlertDialog(
        onDismissRequest = component::onDoneClicked,
        modifier = modifier,
        title = { Text(stringResource(Res.string.settings_blocked)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(Res.string.settings_blocked_body), style = MaterialTheme.typography.bodyMedium)
                if (model.peers.isEmpty()) {
                    Text(
                        text = stringResource(Res.string.settings_blocked_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                } else {
                    model.peers.forEach { peer ->
                        BlockedPeerRow(peer, onUnblock = { component.onUnblockClicked(peer.chat) })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = component::onDoneClicked, shapes = settingsButtonShapes()) {
                Text(stringResource(Res.string.settings_done))
            }
        },
    )
}

/** At least 56 dp: avatar 40, name and "Blocked 10 Nov", Unblock. */
@Composable
private fun BlockedPeerRow(peer: PeerItem, onUnblock: () -> Unit) {
    val unblockLabel = stringResource(Res.string.settings_unblock_label, peer.name)
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IdentityAvatar(peer.initial, peer.colorIndex, AvatarSize.Medium)
        Column(Modifier.weight(1f)) {
            Text(peer.name, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(
                text = stringResource(Res.string.settings_blocked_since, settingsDate(peer.since)),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        TextButton(
            onClick = onUnblock,
            shapes = settingsButtonShapes(),
            modifier = Modifier.semantics { contentDescription = unblockLabel },
        ) { Text(stringResource(Res.string.settings_unblock)) }
    }
}

@Preview
@Composable
private fun BlockedPeersLightPreview() {
    AppTheme(darkTheme = false) { BlockedPeersDialog(PreviewBlockedPeersComponent()) }
}

@Preview
@Composable
private fun BlockedPeersDarkPreview() {
    AppTheme(darkTheme = true) { BlockedPeersDialog(PreviewBlockedPeersComponent()) }
}

@Preview
@Composable
private fun BlockedPeersEmptyPreview() {
    AppTheme(darkTheme = false) { BlockedPeersDialog(PreviewBlockedPeersComponent(empty = true)) }
}
