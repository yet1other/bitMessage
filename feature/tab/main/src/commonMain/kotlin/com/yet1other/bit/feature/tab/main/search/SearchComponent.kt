package com.yet1other.bit.feature.tab.main.search

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.domain.chat.ChatId
import kotlinx.serialization.Serializable

/**
 * N3 search: one page over the tabs that finds chats (and, once the domain has them, people and message text).
 * Opened from the round button on Chats or People; everything runs on this phone, nothing goes over the radio.
 */
interface SearchComponent {
    val model: Value<Model>

    /** Predictive back: 0 at rest, up to 1 while the back gesture is held (the page shrinks with it). */
    val backProgress: Value<Float>

    fun onQueryChanged(query: String)

    /** The keyboard's search key: keeps the query in Recent. */
    fun onSearchSubmitted()

    /** Fills the field with a recent query. */
    fun onRecentClicked(query: String)

    fun onRecentRemoved(query: String)

    fun onRecentsCleared()

    /** A result or a Nearby now avatar: keeps a typed query in Recent and opens the chat under the closing search. */
    fun onChatClicked(id: ChatId)

    /** The back arrow, Esc, or a finished back gesture. */
    fun onCloseClicked()

    /** Where search was opened; it sets the placeholder (and later the starting filter). */
    @Serializable
    enum class Origin { Chats, People }

    data class Model(
        val origin: Origin,
        val query: String,
        /** Nothing typed: people in range, one tap opens the chat. Up to four. */
        val nearby: List<Person>,
        /** Nothing typed: up to five queries, newest first. */
        val recents: List<String>,
        /** The results below, or null while nothing is typed or the 150 ms after the last key has not passed. */
        val results: Results?,
    )

    data class Results(
        /** The query these results are for; the no-results page quotes it. */
        val query: String,
        val chats: List<ChatHit>,
    )

    data class Person(
        val id: ChatId,
        val name: String,
        val initials: String,
        val colorIndex: Int?,
    )

    data class ChatHit(
        val id: ChatId,
        val name: String,
        val initials: String,
        val colorIndex: Int?,
        val nearby: Boolean,
        /** Characters of [name] that matched, for the tertiary-container mark. */
        val nameMatch: IntRange?,
        /** The last message, the line under the name. */
        val line: String?,
        /** Characters of [line] that matched, when the name did not. */
        val lineMatch: IntRange?,
    )

    sealed interface Output {
        data class OpenChat(val id: ChatId) : Output
        data object Close : Output
    }

    fun interface Factory {
        operator fun invoke(
            componentContext: ComponentContext,
            origin: Origin,
            recents: RecentSearches,
            onOutput: (Output) -> Unit,
        ): SearchComponent
    }
}
