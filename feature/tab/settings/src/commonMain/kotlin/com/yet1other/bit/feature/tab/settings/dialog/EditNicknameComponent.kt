package com.yet1other.bit.feature.tab.settings.dialog

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value

/** C10 Edit nickname dialog: a text field, Save and Cancel. */
interface EditNicknameComponent {
    val model: Value<Model>

    fun onTextChanged(text: String)

    fun onSaveClicked()

    fun onCancelClicked()

    data class Model(
        val text: String,
        /** The text is not a valid nickname (shown after Save). */
        val error: Boolean,
    )

    fun interface Factory {
        /** [nickname]: the current nickname, the text the field starts with. [onFinished]: saved or cancelled. */
        operator fun invoke(
            componentContext: ComponentContext,
            nickname: String,
            onFinished: () -> Unit,
        ): EditNicknameComponent
    }
}
