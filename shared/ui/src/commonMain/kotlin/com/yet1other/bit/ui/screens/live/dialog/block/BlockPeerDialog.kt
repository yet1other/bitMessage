package com.yet1other.bit.ui.screens.live.dialog.block

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.tooling.preview.Preview
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.yet1other.bit.feature.live.dialog.block.BlockPeerComponent
import com.yet1other.bit.feature.live.dialog.block.PreviewBlockPeerComponent
import com.yet1other.bit.resources.AppTheme
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.ic_block
import com.yet1other.bit.resources.live_block_body
import com.yet1other.bit.resources.live_block_confirm
import com.yet1other.bit.resources.live_block_title
import com.yet1other.bit.resources.live_nickname_with_suffix
import com.yet1other.bit.ui.common.ConfirmDialog
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * "Block Alex #B71C?" from the Live area menus (the C7 profile's block confirmation): block icon, "Alex cannot
 * send you messages. You can unblock Alex in Settings, Privacy.", Cancel / Block in the error colour.
 */
@Composable
internal fun BlockPeerDialog(component: BlockPeerComponent) {
    val model by component.model.subscribeAsState()
    val suffix = model.fingerprintSuffix
    val name = if (suffix != null) {
        stringResource(Res.string.live_nickname_with_suffix, model.nickname, suffix)
    } else {
        model.nickname
    }
    ConfirmDialog(
        title = stringResource(Res.string.live_block_title, name),
        text = stringResource(Res.string.live_block_body, model.nickname),
        icon = painterResource(Res.drawable.ic_block),
        confirmLabel = stringResource(Res.string.live_block_confirm),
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
    AppTheme(darkTheme = true) { BlockPeerDialog(PreviewBlockPeerComponent(fingerprintSuffix = null, nickname = "Nino")) }
}
