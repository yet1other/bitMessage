package com.yet1other.bit.feature.tab.main.search

import com.arkivanov.mvikotlin.core.utils.isAssertOnMainThreadEnabled
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.yet1other.bit.domain.chat.ChatHeader
import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.domain.chat.ChatMessage
import com.yet1other.bit.domain.chat.ChatRepository
import com.yet1other.bit.domain.chat.ChatSummary
import com.yet1other.bit.domain.chat.LastMessage
import com.yet1other.bit.domain.chat.SendResult
import com.yet1other.bit.feature.tab.main.search.mapper.toModel
import com.yet1other.bit.feature.tab.main.search.store.SearchStore
import com.yet1other.bit.feature.tab.main.search.store.SearchStoreFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class SearchStoreTest {

    private val chats = MutableStateFlow(
        listOf(
            chat(1, "Levan · 0D44", nearby = true, text = "Sam is with me"),
            chat(2, "Nika · 91C0", nearby = false, text = "ok"),
            chat(3, "Sara · 3F2A", nearby = true, text = null),
            chat(4, "Tsasha · 12AB", nearby = true, text = "water"),
        ),
    )
    private val repository = object : ChatRepository {
        override fun chats(): Flow<List<ChatSummary>> = chats
        override fun chat(id: ChatId): Flow<ChatHeader?> = emptyFlow()
        override fun messages(id: ChatId): Flow<List<ChatMessage>> = emptyFlow()
        override suspend fun sendText(chat: ChatId, text: String) = SendResult.Committed
    }

    private val dispatcher = StandardTestDispatcher()
    private val recents = InMemoryRecentSearches()
    private lateinit var store: SearchStore

    private val model get() = store.state.toModel(SearchComponent.Origin.Chats)

    @BeforeTest
    fun setUp() {
        isAssertOnMainThreadEnabled = false
        Dispatchers.setMain(dispatcher)
        store = SearchStoreFactory(DefaultStoreFactory(), repository).create(recents)
        dispatcher.scheduler.runCurrent()
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
        isAssertOnMainThreadEnabled = true
    }

    @Test
    fun nothingTypedShowsUpToFourPeopleInRangeAndNoResults() {
        assertEquals(listOf(ChatId(1), ChatId(3), ChatId(4)), model.nearby.map { it.id })
        assertNull(model.results)
    }

    @Test
    fun resultsWaitFor150MillisecondsAfterTheLastKey() {
        store.accept(SearchStore.Intent.ChangeQuery("s"))
        dispatcher.scheduler.advanceTimeBy(100)
        store.accept(SearchStore.Intent.ChangeQuery("sa"))
        dispatcher.scheduler.advanceTimeBy(149)
        dispatcher.scheduler.runCurrent()
        assertEquals("sa", model.query)
        assertNull(model.results, "the field shows the text at once, results wait")

        dispatcher.scheduler.advanceTimeBy(2)
        dispatcher.scheduler.runCurrent()
        assertEquals("sa", model.results?.query)
    }

    @Test
    fun namesThatStartWithTheQueryComeFirstThenNamesThenLastMessages() {
        search("sa")

        val hits = model.results!!.chats
        assertEquals(listOf(ChatId(3), ChatId(4), ChatId(1)), hits.map { it.id })
        assertEquals(0..1, hits[0].nameMatch)
        assertEquals(1..2, hits[1].nameMatch)
        assertNull(hits[2].nameMatch)
        assertEquals(0..1, hits[2].lineMatch, "Levan is found by \"Sam is with me\"")
    }

    @Test
    fun noResultsKeepsTheQueryTheyAreFor() {
        search("zebra")

        assertEquals("zebra", model.results?.query)
        assertEquals(emptyList(), model.results?.chats)
    }

    @Test
    fun clearingTheFieldGoesBackToTheEmptyPageAtOnce() {
        search("sa")
        store.accept(SearchStore.Intent.ChangeQuery(""))

        assertNull(model.results)
    }

    @Test
    fun aQueryIsKeptInRecentOnlyWhenSaved() {
        search("water")
        assertEquals(emptyList(), model.recents, "typing alone saves nothing")

        store.accept(SearchStore.Intent.SaveQuery)
        dispatcher.scheduler.runCurrent()
        assertEquals(listOf("water"), model.recents)
    }

    @Test
    fun recentKeepsFiveNewestFirstWithoutDuplicates() {
        listOf("a", "b", "c", "d", "e", "f", "C").forEach {
            store.accept(SearchStore.Intent.ChangeQuery(it))
            store.accept(SearchStore.Intent.SaveQuery)
        }
        dispatcher.scheduler.runCurrent()

        assertEquals(listOf("C", "f", "e", "d", "b"), model.recents)
    }

    @Test
    fun oneRecentCanBeRemovedOrAllCleared() {
        recents.add("water")
        recents.add("Sara")
        store.accept(SearchStore.Intent.RemoveRecent("water"))
        dispatcher.scheduler.runCurrent()
        assertEquals(listOf("Sara"), model.recents)

        store.accept(SearchStore.Intent.ClearRecents)
        dispatcher.scheduler.runCurrent()
        assertEquals(emptyList(), model.recents)
    }

    @Test
    fun resultsFollowNewChats() {
        search("giorgi")
        assertEquals(emptyList(), model.results?.chats)

        chats.value = chats.value + chat(5, "Giorgi · 77B1", nearby = false, text = null)
        dispatcher.scheduler.runCurrent()

        assertEquals(listOf(ChatId(5)), model.results?.chats?.map { it.id })
    }

    private fun search(query: String) {
        store.accept(SearchStore.Intent.ChangeQuery(query))
        dispatcher.scheduler.advanceTimeBy(SearchStore.DEBOUNCE_MILLIS + 1)
        dispatcher.scheduler.runCurrent()
    }

    private fun chat(id: Long, name: String, nearby: Boolean, text: String?) = ChatSummary(
        id = ChatId(id),
        peerCode = name,
        nearby = nearby,
        lastMessage = text?.let { LastMessage(it, mine = false, status = null, at = at) },
        lastActivity = at,
    )

    private companion object {
        val at = Instant.parse("2026-12-11T18:00:00Z")
    }
}
