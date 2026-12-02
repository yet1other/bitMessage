package com.yet1other.bit.feature.home.store

import com.arkivanov.mvikotlin.core.store.Store
import com.yet1other.bit.domain.chat.ChatSummary

internal interface HomeStore : Store<Nothing, HomeStore.State, Nothing> {

    data class State(
        val chats: List<ChatSummary> = emptyList(),
    )

    sealed interface Action {
        data object ObserveChats : Action
    }

    sealed interface Msg {
        data class ChatsLoaded(val chats: List<ChatSummary>) : Msg
    }
}
