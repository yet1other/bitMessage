package com.yet1other.bit.ui.screens.tab.settings.dialog

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.yet1other.bit.domain.settings.ThemeMode
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.action_cancel
import com.yet1other.bit.resources.theme_dark
import com.yet1other.bit.resources.theme_light
import com.yet1other.bit.resources.theme_system
import com.yet1other.bit.resources.theme_title
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** C10 Appearance: the Theme choice (radio). */
@Composable
internal fun ThemeDialog(theme: ThemeMode, onSelect: (ThemeMode) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) } },
        title = { Text(stringResource(Res.string.theme_title)) },
        text = {
            Column(Modifier.selectableGroup()) {
                ThemeMode.entries.forEach { mode ->
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .selectable(theme == mode, role = Role.RadioButton) { onSelect(mode) }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = theme == mode, onClick = null)
                        Spacer(Modifier.size(16.dp))
                        Text(stringResource(mode.label()))
                    }
                }
            }
        },
    )
}

private fun ThemeMode.label(): StringResource = when (this) {
    ThemeMode.System -> Res.string.theme_system
    ThemeMode.Light -> Res.string.theme_light
    ThemeMode.Dark -> Res.string.theme_dark
}
