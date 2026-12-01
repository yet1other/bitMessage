package com.yet1other.bit.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.yet1other.bit.domain.settings.ThemeMode
import com.yet1other.bit.feature.settings.PreviewSettingsComponent
import com.yet1other.bit.feature.settings.SettingsComponent
import com.yet1other.bit.feature.settings.SettingsComponent.Dialog
import com.yet1other.bit.feature.settings.SettingsComponent.Page
import com.yet1other.bit.resources.AppTheme
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.*
import com.yet1other.bit.ui.common.FingerprintBlock
import com.yet1other.bit.ui.common.IdentityAvatar
import com.yet1other.bit.ui.common.QrTile
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** C10 Settings, M2 minimal form (Settings.dc.html: main and About). [bottomBar] is the app's tab bar. */
@Composable
fun SettingsContent(component: SettingsComponent, modifier: Modifier = Modifier, bottomBar: @Composable () -> Unit = {}) {
    val model by component.model.subscribeAsState()

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    if (model.page == Page.About) {
                        IconButton(onClick = component::onBackClicked) {
                            Icon(painterResource(Res.drawable.ic_arrow_back), stringResource(Res.string.action_back))
                        }
                    }
                },
                title = { Text(stringResource(if (model.page == Page.About) Res.string.settings_about else Res.string.settings_title)) },
            )
        },
        bottomBar = { if (model.page == Page.Main) bottomBar() },
    ) { padding ->
        Column(
            modifier = Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (model.page) {
                Page.Main -> Main(model, component)
                Page.About -> About(model)
            }
        }
    }

    when (val dialog = model.dialog) {
        null -> Unit
        Dialog.MyQrCode -> AlertDialog(
            onDismissRequest = component::onDismiss,
            confirmButton = { TextButton(onClick = component::onDismiss) { Text(stringResource(Res.string.action_ok)) } },
            title = { Text(stringResource(Res.string.settings_my_qr)) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    QrTile(model.qrText, stringResource(Res.string.ob_qr_label))
                    FingerprintBlock(stringResource(Res.string.fingerprint), model.fingerprint)
                    Text(stringResource(Res.string.ob_qr_later), style = MaterialTheme.typography.bodySmall)
                }
            },
        )
        is Dialog.EditNickname -> AlertDialog(
            onDismissRequest = component::onDismiss,
            confirmButton = { TextButton(onClick = component::onNicknameSaved) { Text(stringResource(Res.string.action_save)) } },
            dismissButton = { TextButton(onClick = component::onDismiss) { Text(stringResource(Res.string.action_cancel)) } },
            title = { Text(stringResource(Res.string.nickname_title)) },
            text = {
                TextField(
                    value = dialog.text,
                    onValueChange = component::onNicknameChanged,
                    isError = dialog.error,
                    singleLine = true,
                    supportingText = {
                        Text(stringResource(if (dialog.error) Res.string.ob_nickname_error else Res.string.ob_nickname_help))
                    },
                )
            },
        )
        Dialog.Theme -> AlertDialog(
            onDismissRequest = component::onDismiss,
            confirmButton = { TextButton(onClick = component::onDismiss) { Text(stringResource(Res.string.action_cancel)) } },
            title = { Text(stringResource(Res.string.theme_title)) },
            text = {
                Column(Modifier.selectableGroup()) {
                    ThemeMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .selectable(model.theme == mode, role = Role.RadioButton) { component.onThemeSelected(mode) }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = model.theme == mode, onClick = null)
                            Spacer(Modifier.size(16.dp))
                            Text(stringResource(mode.label()))
                        }
                    }
                }
            },
        )
    }
}

@Composable
private fun ColumnScope.Main(model: SettingsComponent.Model, component: SettingsComponent) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                IdentityAvatar(model.initial, model.colorIndex, size = 56.dp)
                Text(model.nickname, style = MaterialTheme.typography.titleLarge)
            }
            val groups = model.fingerprint.split(" ")
            Row(
                modifier = Modifier.fillMaxWidth().clickable(onClick = component::onFingerprintToggled),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (model.fingerprintOpen) model.fingerprint else groups.take(2).joinToString(" ") + " …",
                    style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    painterResource(if (model.fingerprintOpen) Res.drawable.ic_expand_less else Res.drawable.ic_expand_more),
                    stringResource(if (model.fingerprintOpen) Res.string.fingerprint_hide else Res.string.fingerprint_show),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = component::onMyQrCodeClicked) {
                    Icon(painterResource(Res.drawable.ic_qr_code), null, Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(stringResource(Res.string.settings_my_qr))
                }
                TextButton(onClick = component::onEditClicked) { Text(stringResource(Res.string.action_edit)) }
            }
        }
    }
    OutlinedCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(painterResource(Res.drawable.ic_info), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(Res.string.settings_no_recovery), style = MaterialTheme.typography.bodyMedium)
        }
    }
    SettingRow(Res.drawable.ic_palette, Res.string.settings_appearance, stringResource(model.theme.summary()), component::onAppearanceClicked)
    SettingRow(Res.drawable.ic_info, Res.string.settings_about, stringResource(Res.string.settings_version, model.version), component::onAboutClicked)
}

@Composable
private fun SettingRow(icon: DrawableResource, title: StringResource, summary: String, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = { Icon(painterResource(icon), null) },
        headlineContent = { Text(stringResource(title)) },
        supportingContent = { Text(summary) },
        trailingContent = { Icon(painterResource(Res.drawable.ic_chevron_right), null) },
    )
}

@Composable
private fun About(model: SettingsComponent.Model) {
    ListItem(
        leadingContent = { Icon(painterResource(Res.drawable.ic_info), null) },
        headlineContent = { Text(stringResource(Res.string.about_version)) },
        supportingContent = { Text(model.version) },
    )
    ListItem(
        leadingContent = { Icon(painterResource(Res.drawable.ic_share), null) },
        headlineContent = { Text(stringResource(Res.string.about_protocol)) },
        supportingContent = { Text(model.protocolVersion.toString()) },
    )
}

private fun ThemeMode.label(): StringResource = when (this) {
    ThemeMode.System -> Res.string.theme_system
    ThemeMode.Light -> Res.string.theme_light
    ThemeMode.Dark -> Res.string.theme_dark
}

private fun ThemeMode.summary(): StringResource = when (this) {
    ThemeMode.System -> Res.string.theme_system_summary
    ThemeMode.Light -> Res.string.theme_light
    ThemeMode.Dark -> Res.string.theme_dark
}

@Preview
@Composable
private fun SettingsPreview() {
    AppTheme { SettingsContent(PreviewSettingsComponent()) }
}
