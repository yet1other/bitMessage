package com.yet1other.bit.feature.groupchat.page.members.dialog.rename

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value

/**
 * "Rename group" dialog (Groupmgmt-states, Limits): a "Group name" field, the line "Everyone in the group sees the
 * new name.", the counter, Cancel / Save. The name stops at 48 bytes of UTF-8 (a paste is cut at the last whole
 * character); the counter shows from 80 % of the limit and counts characters, never bytes.
 *
 * No Default yet: **M6** (`GroupRepository.rename`, sent to the members through the Outbox). A small store then
 * (text, validation), like `EditNicknameComponent`.
 */
interface RenameGroupComponent {
    val model: Value<Model>

    fun onNameChanged(name: String)

    fun onSaveClicked()

    fun onCancelClicked()

    data class Model(
        val name: String,
        /** Characters left, from 80 % of 48 bytes; null below that. */
        val counter: Int?,
        /** Not blank and not the current name. */
        val canSave: Boolean,
    )

    sealed interface Output {
        data class Saved(val name: String) : Output

        data object Cancelled : Output
    }

    fun interface Factory {
        /** [name]: the current name, the text the field starts with. */
        operator fun invoke(
            componentContext: ComponentContext,
            name: String,
            onOutput: (Output) -> Unit,
        ): RenameGroupComponent
    }
}
