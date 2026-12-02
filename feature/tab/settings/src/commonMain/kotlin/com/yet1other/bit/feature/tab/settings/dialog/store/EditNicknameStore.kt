package com.yet1other.bit.feature.tab.settings.dialog.store

import com.arkivanov.mvikotlin.core.store.Store

internal interface EditNicknameStore :
    Store<EditNicknameStore.Intent, EditNicknameStore.State, EditNicknameStore.Label> {

    sealed interface Intent {
        data class ChangeText(val text: String) : Intent
        data object Save : Intent
    }

    data class State(
        val text: String,
        val error: Boolean = false,
    )

    sealed interface Msg {
        data class TextChanged(val text: String) : Msg
        data object Invalid : Msg
    }

    sealed interface Label {
        /** The new nickname is stored; the dialog closes. */
        data object Saved : Label
    }
}
