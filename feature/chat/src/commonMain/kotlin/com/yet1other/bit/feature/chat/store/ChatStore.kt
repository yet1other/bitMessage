package com.yet1other.bit.feature.chat.store

import com.arkivanov.mvikotlin.core.store.Store
import com.yet1other.bit.domain.chat.ChatHeader
import com.yet1other.bit.domain.chat.ChatMessage
import com.yet1other.bit.domain.chat.MessageKey

internal interface ChatStore : Store<ChatStore.Intent, ChatStore.State, Nothing> {

    sealed interface Intent {
        data class ChangeText(val text: String) : Intent
        data object Send : Intent

        /** Adds [key] to the selection or removes it; starts selection mode when it was empty. */
        data class ToggleSelection(val key: MessageKey) : Intent

        /** Ends selection mode. */
        data object ClearSelection : Intent
    }

    data class State(
        val header: ChatHeader? = null,
        val messages: List<ChatMessage> = emptyList(),
        val text: String = "",
        /** A send waits for its commit; the draft stays until then (architecture §8.3). */
        val committing: Boolean = false,
        /** Selection mode while not empty. Only keys of [messages]. */
        val selection: Set<MessageKey> = emptySet(),
    )

    sealed interface Action {
        data object Observe : Action
    }

    sealed interface Msg {
        data class HeaderLoaded(val header: ChatHeader?) : Msg
        data class MessagesLoaded(val messages: List<ChatMessage>) : Msg
        data class TextChanged(val text: String) : Msg
        data class Committing(val on: Boolean) : Msg
        data class SelectionToggled(val key: MessageKey) : Msg
        data object SelectionCleared : Msg
    }
}
