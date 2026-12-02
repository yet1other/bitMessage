package com.yet1other.bit.ui.screens.tab.settings.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.yet1other.bit.feature.tab.settings.list.SettingsComponent
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.action_ok
import com.yet1other.bit.resources.fingerprint
import com.yet1other.bit.resources.ob_qr_label
import com.yet1other.bit.resources.ob_qr_later
import com.yet1other.bit.resources.settings_my_qr
import com.yet1other.bit.ui.common.FingerprintBlock
import com.yet1other.bit.ui.common.QrTile
import org.jetbrains.compose.resources.stringResource

/** C10 My QR code: the QR code and the full fingerprint. */
@Composable
internal fun MyQrCodeDialog(model: SettingsComponent.Model, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_ok)) } },
        title = { Text(stringResource(Res.string.settings_my_qr)) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                QrTile(model.qrText, stringResource(Res.string.ob_qr_label))
                FingerprintBlock(stringResource(Res.string.fingerprint), model.fingerprint)
                Text(stringResource(Res.string.ob_qr_later), style = MaterialTheme.typography.bodySmall)
            }
        },
    )
}
