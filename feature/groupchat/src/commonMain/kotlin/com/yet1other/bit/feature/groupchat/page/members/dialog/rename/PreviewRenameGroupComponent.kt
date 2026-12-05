package com.yet1other.bit.feature.groupchat.page.members.dialog.rename

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.feature.groupchat.ByteLimit
import com.yet1other.bit.feature.groupchat.GroupLimits
import com.yet1other.bit.feature.groupchat.page.members.dialog.rename.RenameGroupComponent.Output

/**
 * For Compose previews and UI tests. [current]: the group's name now; [text]: what the field holds (the Limits
 * board draws "Лагерь Б, восточный край" with 2 left). Typing applies the 48-byte stop and the counter.
 */
class PreviewRenameGroupComponent(
    private val current: String = "Camp B",
    text: String = "Camp B east",
    private val onOutput: (Output) -> Unit = {},
) : RenameGroupComponent {
    private val state = MutableValue(modelOf(text))
    override val model: Value<RenameGroupComponent.Model> = state

    override fun onNameChanged(name: String) {
        state.value = modelOf(ByteLimit.fit(name, GroupLimits.NAME_MAX_BYTES))
    }

    override fun onSaveClicked() {
        if (state.value.canSave) onOutput(Output.Saved(state.value.name.trim()))
    }

    override fun onCancelClicked() = onOutput(Output.Cancelled)

    private fun modelOf(name: String) = RenameGroupComponent.Model(
        name = name,
        counter = ByteLimit.charsLeft(name, GroupLimits.NAME_MAX_BYTES),
        canSave = name.isNotBlank() && name.trim() != current,
    )
}
