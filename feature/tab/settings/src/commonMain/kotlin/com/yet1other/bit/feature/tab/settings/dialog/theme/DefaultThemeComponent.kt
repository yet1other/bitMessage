package com.yet1other.bit.feature.tab.settings.dialog.theme

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.domain.settings.ThemeMode
import com.yet1other.bit.feature.tab.settings.dialog.choice.ChoiceComponent
import com.yet1other.bit.feature.tab.settings.dialog.choice.DefaultChoiceComponent
import dev.zacsweers.metro.Inject

internal class DefaultThemeComponent(
    private val choice: ChoiceComponent<ThemeMode>,
) : ThemeComponent {
    override val model: Value<ChoiceComponent.Model<ThemeMode>> get() = choice.model

    override fun onOptionSelected(option: ThemeMode) = choice.onOptionSelected(option)

    override fun onConfirmClicked() = choice.onConfirmClicked()

    override fun onCancelClicked() = choice.onCancelClicked()
}

@Inject
internal class DefaultThemeComponentFactory : ThemeComponent.Factory {
    override fun invoke(
        componentContext: ComponentContext,
        selected: ThemeMode,
        onOutput: (ChoiceComponent.Output<ThemeMode>) -> Unit,
    ): ThemeComponent =
        DefaultThemeComponent(DefaultChoiceComponent(componentContext, ThemeMode.entries, selected, onOutput))
}
