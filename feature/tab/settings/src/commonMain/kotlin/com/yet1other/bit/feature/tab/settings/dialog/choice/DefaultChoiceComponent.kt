package com.yet1other.bit.feature.tab.settings.dialog.choice

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value

/** The selection lives here until OK; the parent applies [ChoiceComponent.Output.Confirmed] and closes the dialog. */
internal class DefaultChoiceComponent<T : Any>(
    componentContext: ComponentContext,
    options: List<T>,
    selected: T,
    private val onOutput: (ChoiceComponent.Output<T>) -> Unit,
) : ChoiceComponent<T>, ComponentContext by componentContext {

    private val state = MutableValue(ChoiceComponent.Model(options, selected))

    override val model: Value<ChoiceComponent.Model<T>> = state

    override fun onOptionSelected(option: T) {
        state.value = state.value.copy(selected = option)
    }

    override fun onConfirmClicked() = onOutput(ChoiceComponent.Output.Confirmed(state.value.selected))

    override fun onCancelClicked() = onOutput(ChoiceComponent.Output.Cancelled)
}
