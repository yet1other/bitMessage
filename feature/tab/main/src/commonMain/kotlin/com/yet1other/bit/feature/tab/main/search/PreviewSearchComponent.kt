package com.yet1other.bit.feature.tab.main.search

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.domain.chat.ChatId

/** Fixed search pages for previews and screenshots. */
class PreviewSearchComponent(model: SearchComponent.Model = empty()) : SearchComponent {
    override val model: Value<SearchComponent.Model> = MutableValue(model)
    override val backProgress: Value<Float> = MutableValue(0f)

    override fun onQueryChanged(query: String) = Unit
    override fun onSearchSubmitted() = Unit
    override fun onRecentClicked(query: String) = Unit
    override fun onRecentRemoved(query: String) = Unit
    override fun onRecentsCleared() = Unit
    override fun onChatClicked(id: ChatId) = Unit
    override fun onCloseClicked() = Unit

    companion object {
        private val people = listOf(
            SearchComponent.Person(ChatId(1), "Sara · 3F2A", "S", 3),
            SearchComponent.Person(ChatId(2), "Nika · 91C0", "N", 1),
            SearchComponent.Person(ChatId(3), "Levan · 0D44", "L", 5),
        )

        /** Open, nothing typed (frame 3). */
        fun empty(origin: SearchComponent.Origin = SearchComponent.Origin.Chats) = SearchComponent.Model(
            origin = origin,
            query = "",
            nearby = people,
            recents = listOf("sa", "water", "Levan"),
            results = null,
        )

        /** Typing "sa" (frame 10, phase 1). */
        fun results(origin: SearchComponent.Origin = SearchComponent.Origin.Chats) = SearchComponent.Model(
            origin = origin,
            query = "sa",
            nearby = people,
            recents = emptyList(),
            results = SearchComponent.Results(
                query = "sa",
                chats = listOf(
                    SearchComponent.ChatHit(ChatId(1), "Sara · 3F2A", "S", 3, true, 0..1, "On my way to the shelter", null),
                    SearchComponent.ChatHit(ChatId(4), "Giorgi · 77B1", "G", 7, false, null, "Is the road safe now?", 13..14),
                ),
            ),
        )

        /** No results (frame 11). */
        fun none() = SearchComponent.Model(
            origin = SearchComponent.Origin.Chats,
            query = "zebra",
            nearby = people,
            recents = emptyList(),
            results = SearchComponent.Results(query = "zebra", chats = emptyList()),
        )
    }
}
