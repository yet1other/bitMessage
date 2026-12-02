package com.yet1other.bit.ui.screens.tab.settings.list

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.yet1other.bit.domain.settings.ThemeMode
import com.yet1other.bit.feature.tab.settings.list.PreviewSettingsComponent
import com.yet1other.bit.feature.tab.settings.list.SettingsComponent
import com.yet1other.bit.resources.AppTheme
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.action_edit
import com.yet1other.bit.resources.fingerprint_hide
import com.yet1other.bit.resources.fingerprint_show
import com.yet1other.bit.resources.ic_chevron_right
import com.yet1other.bit.resources.ic_expand_less
import com.yet1other.bit.resources.ic_expand_more
import com.yet1other.bit.resources.ic_info
import com.yet1other.bit.resources.ic_palette
import com.yet1other.bit.resources.ic_qr_code
import com.yet1other.bit.resources.settings_about
import com.yet1other.bit.resources.settings_appearance
import com.yet1other.bit.resources.settings_my_qr
import com.yet1other.bit.resources.settings_no_recovery
import com.yet1other.bit.resources.settings_title
import com.yet1other.bit.resources.settings_version
import com.yet1other.bit.resources.theme_dark
import com.yet1other.bit.resources.theme_light
import com.yet1other.bit.resources.theme_system_summary
import com.yet1other.bit.ui.common.IdentityAvatar
import com.yet1other.bit.ui.screens.tab.settings.dialog.SettingsDialog
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * C10 Settings list. [selected]: the subpage open next to the list (two panes), marked.
 */
@Composable
fun SettingsContent(
    component: SettingsComponent,
    modifier: Modifier = Modifier,
    selected: SettingsComponent.Page? = null,
) {
    val model by component.model.subscribeAsState()

    Scaffold(
        modifier = modifier,
    ) { padding ->
        Column(
            modifier = Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Main(model, selected, component)
        }
    }

    SettingsDialog(component = component, model = model)
}

@Composable
private fun Main(model: SettingsComponent.Model, selected: SettingsComponent.Page?, component: SettingsComponent) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                IdentityAvatar(model.initial, model.colorIndex, size = 56.dp)
                Text(model.nickname, style = MaterialTheme.typography.titleLarge)
            }
            val groups = model.fingerprint.split(" ")
            Row(
                modifier = Modifier.fillMaxWidth()
                    .clickable(onClick = component::onFingerprintToggled),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (model.fingerprintOpen) model.fingerprint else groups.take(2)
                        .joinToString(" ") + " …",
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
            Icon(
                painterResource(Res.drawable.ic_info),
                null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                stringResource(Res.string.settings_no_recovery),
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
    SettingRow(
        icon = Res.drawable.ic_palette,
        title = Res.string.settings_appearance,
        summary = stringResource(model.theme.summary()),
        onClick = component::onAppearanceClicked,
    )
    SettingRow(
        icon = Res.drawable.ic_info,
        title = Res.string.settings_about,
        summary = stringResource(Res.string.settings_version, model.version),
        onClick = component::onAboutClicked,
        selected = selected == SettingsComponent.Page.About,
    )
}

@Composable
private fun SettingRow(
    icon: DrawableResource,
    title: StringResource,
    summary: String,
    onClick: () -> Unit,
    selected: Boolean = false,
) {
    ListItem(
        modifier = Modifier.selectable(selected = selected, onClick = onClick),
        colors = if (selected) {
            ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
        } else {
            ListItemDefaults.colors()
        },
        leadingContent = { Icon(painterResource(icon), null) },
        headlineContent = { Text(stringResource(title)) },
        supportingContent = { Text(summary) },
        trailingContent = { Icon(painterResource(Res.drawable.ic_chevron_right), null) },
    )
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
