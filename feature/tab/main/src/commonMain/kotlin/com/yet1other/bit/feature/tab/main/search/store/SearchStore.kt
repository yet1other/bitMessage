package com.yet1other.bit.feature.tab.main.search.store

import com.arkivanov.mvikotlin.core.store.Store
import com.yet1other.bit.domain.chat.ChatSummary

internal interface SearchStore : Store<SearchStore.Intent, SearchStore.State, Nothing> {

    sealed interface Intent {
        data class ChangeQuery(val query: String) : Intent

        /** Keeps the current query in Recent (the search key, or opening a result). */
        data object SaveQuery : Intent

        data class RemoveRecent(val query: String) : Intent

        data object ClearRecents : Intent
    }

    data class State(
        val query: String = "",
        /** What the results are for: [query] 150 ms after the last key; blank while nothing is typed. */
        val searched: String = "",
        val chats: List<ChatSummary> = emptyList(),
        val recents: List<String> = emptyList(),
    )

    sealed interface Action {
        data object ObserveChats : Action
        data object ObserveRecents : Action
    }

    sealed interface Msg {
        data class QueryChanged(val query: String) : Msg
        data class Searched(val query: String) : Msg
        data class ChatsLoaded(val chats: List<ChatSummary>) : Msg
        data class RecentsLoaded(val recents: List<String>) : Msg
    }

    companion object {
        /** N3: results update 150 ms after the last key. */
        const val DEBOUNCE_MILLIS = 150L
    }
}
