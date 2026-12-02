package com.yet1other.bit.feature.tab.settings.dialog

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value

/** For Compose previews and UI tests. */
class PreviewEditNicknameComponent(text: String = "Ruslan", error: Boolean = false) : EditNicknameComponent {
    override val model: Value<EditNicknameComponent.Model> = MutableValue(EditNicknameComponent.Model(text, error))
    override fun onTextChanged(text: String) = Unit
    override fun onSaveClicked() = Unit
    override fun onCancelClicked() = Unit
}
