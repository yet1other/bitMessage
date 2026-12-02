package com.yet1other.bit.feature.tab.settings.list

import com.arkivanov.decompose.Child
import com.arkivanov.decompose.router.slot.ChildSlot
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.domain.settings.ThemeMode

/** For Compose previews and UI tests. */
class PreviewSettingsComponent(dialog: SettingsComponent.Dialog? = null) : SettingsComponent {
    override val model: Value<SettingsComponent.Model> = MutableValue(
        SettingsComponent.Model(
            nickname = "Ruslan",
            initial = "R",
            colorIndex = 4,
            fingerprint = "3F2A 9C1E 77B0 D45A 0E8C 21F7 B9A3 6D0C",
            fingerprintOpen = false,
            qrText = "bitmessage:fp:3f2a",
            theme = ThemeMode.System,
            version = "1.0",
        ),
    )

    override val dialogSlot: Value<ChildSlot<*, SettingsComponent.Dialog>> =
        MutableValue(ChildSlot(dialog?.let { Child.Created(configuration = it, instance = it) }))

    override fun onFingerprintToggled() = Unit
    override fun onMyQrCodeClicked() = Unit
    override fun onEditClicked() = Unit
    override fun onAppearanceClicked() = Unit
    override fun onThemeSelected(mode: ThemeMode) = Unit
    override fun onAboutClicked() = Unit
    override fun onDialogDismissed() = Unit
}
