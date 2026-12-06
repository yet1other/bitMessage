package com.yet1other.bit.ui.screens.media.dialog.connect

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.tooling.preview.Preview
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.yet1other.bit.feature.media.dialog.connect.ConnectPhoneComponent
import com.yet1other.bit.feature.media.dialog.connect.PreviewConnectPhoneComponent
import com.yet1other.bit.resources.AppTheme
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.ic_wifi_tethering
import com.yet1other.bit.resources.media_connect_body
import com.yet1other.bit.resources.media_connect_continue
import com.yet1other.bit.resources.media_connect_title
import com.yet1other.bit.ui.common.ConfirmDialog
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * "Connect to Sam’s phone?" (Media-states, iPhone with an Android phone: the app's text before the iOS "Join Wi-Fi
 * network?" alert): wifi_tethering icon, what happens to the Wi-Fi network, Cancel / Continue.
 */
@Composable
internal fun ConnectPhoneDialog(component: ConnectPhoneComponent) {
    val model by component.model.subscribeAsState()
    ConfirmDialog(
        title = stringResource(Res.string.media_connect_title, model.peerName),
        text = stringResource(Res.string.media_connect_body),
        icon = painterResource(Res.drawable.ic_wifi_tethering),
        confirmLabel = stringResource(Res.string.media_connect_continue),
        onConfirm = component::onContinueClicked,
        onDismissRequest = component::onCancelClicked,
    )
}

@Preview
@Composable
private fun ConnectPhoneLightPreview() {
    AppTheme(darkTheme = false) { ConnectPhoneDialog(PreviewConnectPhoneComponent()) }
}

@Preview
@Composable
private fun ConnectPhoneDarkPreview() {
    AppTheme(darkTheme = true) { ConnectPhoneDialog(PreviewConnectPhoneComponent()) }
}
