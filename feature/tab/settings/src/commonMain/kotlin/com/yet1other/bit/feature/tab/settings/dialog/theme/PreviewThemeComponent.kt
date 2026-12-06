package com.yet1other.bit.feature.tab.settings.dialog.theme

import com.arkivanov.decompose.value.Value
import com.yet1other.bit.domain.settings.ThemeMode
import com.yet1other.bit.feature.tab.settings.dialog.choice.ChoiceComponent
import com.yet1other.bit.feature.tab.settings.dialog.choice.PreviewChoiceComponent

/** For Compose previews and UI tests. */
class PreviewThemeComponent(selected: ThemeMode = ThemeMode.System) : ThemeComponent {
    private val choice = PreviewChoiceComponent(ThemeMode.entries, selected)

    override val model: Value<ChoiceComponent.Model<ThemeMode>> get() = choice.model

    override fun onOptionSelected(option: ThemeMode) = choice.onOptionSelected(option)
    override fun onConfirmClicked() = Unit
    override fun onCancelClicked() = Unit
}
