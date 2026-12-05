package com.yet1other.bit.feature.tab.settings.dialog.nickname

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value

/**
 * C10 Edit nickname dialog: a text field with the counter, Save and Cancel. The field stops at 32 bytes (a paste is
 * cut at the last whole character). The status line under the nickname ("At camp B until Sunday", 60 bytes) is
 * beyond the code: the identity has no status yet.
 */
interface EditNicknameComponent {
    val model: Value<Model>

    fun onTextChanged(text: String)

    fun onSaveClicked()

    fun onCancelClicked()

    data class Model(
        val text: String,
        /** The text is not a valid nickname (shown after Save). */
        val error: Boolean,
        /** "2 left": characters that still fit; null below 80% of the limit (no counter). */
        val left: Int?,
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
