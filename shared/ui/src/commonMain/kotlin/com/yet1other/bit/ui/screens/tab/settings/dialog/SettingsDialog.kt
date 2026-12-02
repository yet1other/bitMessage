package com.yet1other.bit.ui.screens.tab.settings.dialog

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.yet1other.bit.feature.tab.settings.list.SettingsComponent

/** The dialog open in the component's slot, if any. */
@Composable
fun SettingsDialog(component: SettingsComponent, model: SettingsComponent.Model) {
    val slot by component.dialogSlot.subscribeAsState()

    when (val dialog = slot.child?.instance) {
        null -> Unit
        SettingsComponent.Dialog.MyQrCode -> MyQrCodeDialog(model, onDismiss = component::onDialogDismissed)
        is SettingsComponent.Dialog.EditNickname -> EditNicknameDialog(dialog.component)
        SettingsComponent.Dialog.Theme -> ThemeDialog(
            theme = model.theme,
            onSelect = component::onThemeSelected,
            onDismiss = component::onDialogDismissed,
        )
    }
}
