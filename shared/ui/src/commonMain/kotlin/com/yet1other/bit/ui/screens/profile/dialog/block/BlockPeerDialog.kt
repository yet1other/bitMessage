package com.yet1other.bit.ui.screens.profile.dialog.block

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.tooling.preview.Preview
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.yet1other.bit.feature.profile.dialog.block.BlockPeerComponent
import com.yet1other.bit.feature.profile.dialog.block.PreviewBlockPeerComponent
import com.yet1other.bit.resources.AppTheme
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.*
import com.yet1other.bit.ui.common.ConfirmDialog
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * "Block Sam?" (Profile.dc.html "block-confirm"): the block icon, "Sam cannot send you messages. You can unblock Sam
 * in Settings, Privacy.", Cancel and Block in the error colour. Cancel, the scrim and back call
 * [BlockPeerComponent.onCancelClicked].
 */
@Composable
internal fun BlockPeerDialog(component: BlockPeerComponent) {
    val model by component.model.subscribeAsState()
    val name = model.nickname ?: stringResource(Res.string.peer_name, model.code)
    ConfirmDialog(
        title = stringResource(Res.string.profile_block_title, name),
        text = stringResource(Res.string.profile_block_body, name),
        icon = painterResource(Res.drawable.ic_block),
        confirmLabel = stringResource(Res.string.profile_block_confirm),
        onConfirm = component::onBlockClicked,
        onDismissRequest = component::onCancelClicked,
        destructive = true,
    )
}

@Preview
@Composable
private fun BlockPeerLightPreview() {
    AppTheme(darkTheme = false) { BlockPeerDialog(PreviewBlockPeerComponent()) }
}

@Preview
@Composable
private fun BlockPeerDarkPreview() {
    AppTheme(darkTheme = true) { BlockPeerDialog(PreviewBlockPeerComponent(nickname = null)) }
}
