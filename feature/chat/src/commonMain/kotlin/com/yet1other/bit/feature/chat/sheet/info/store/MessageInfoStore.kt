package com.yet1other.bit.feature.chat.sheet.info.store

import com.arkivanov.mvikotlin.core.store.Store
import com.yet1other.bit.domain.chat.ChatMessage

/** One message of a chat, followed as it changes (its status moves on while the sheet is open). */
internal interface MessageInfoStore : Store<Nothing, MessageInfoStore.State, Nothing> {

    /** [message]: null until the first list arrives, and if the message is not in the chat. */
    data class State(val message: ChatMessage? = null)

    sealed interface Action {
        data object Observe : Action
    }

    sealed interface Msg {
        data class Loaded(val message: ChatMessage?) : Msg
    }
}
