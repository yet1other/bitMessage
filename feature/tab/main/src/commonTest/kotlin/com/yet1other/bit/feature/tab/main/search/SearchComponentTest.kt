package com.yet1other.bit.feature.tab.main.search

import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.backhandler.BackDispatcher
import com.arkivanov.essenty.backhandler.BackEvent
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.resume
import com.arkivanov.mvikotlin.core.utils.isAssertOnMainThreadEnabled
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.yet1other.bit.domain.chat.ChatHeader
import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.domain.chat.ChatMessage
import com.yet1other.bit.domain.chat.ChatRepository
import com.yet1other.bit.domain.chat.ChatSummary
import com.yet1other.bit.domain.chat.SendResult
import com.yet1other.bit.feature.tab.main.search.store.SearchStoreFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SearchComponentTest {

    private val repository = object : ChatRepository {
        override fun chats(): Flow<List<ChatSummary>> = flowOf(emptyList())
        override fun chat(id: ChatId): Flow<ChatHeader?> = emptyFlow()
        override fun messages(id: ChatId): Flow<List<ChatMessage>> = emptyFlow()
        override suspend fun sendText(chat: ChatId, text: String) = SendResult.Committed
    }

    private val back = BackDispatcher()
    private val outputs = mutableListOf<SearchComponent.Output>()
    private val recents = InMemoryRecentSearches()

    private fun search(): SearchComponent {
        val lifecycle = LifecycleRegistry().apply { resume() }
        return DefaultSearchComponentFactory(SearchStoreFactory(DefaultStoreFactory(), repository))(
            componentContext = DefaultComponentContext(lifecycle, backHandler = back),
            origin = SearchComponent.Origin.People,
            recents = recents,
            onOutput = { outputs += it },
        )
    }

    @BeforeTest
    fun setUp() {
        isAssertOnMainThreadEnabled = false
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
        isAssertOnMainThreadEnabled = true
    }

    @Test
    fun theBackGestureDrivesTheShrinkAndCancelSpringsBack() {
        val search = search()

        back.startPredictiveBack(BackEvent(progress = 0f))
        back.progressPredictiveBack(BackEvent(progress = 0.4f))
        assertEquals(0.4f, search.backProgress.value)

        back.cancelPredictiveBack()
        assertEquals(0f, search.backProgress.value)
        assertEquals(emptyList(), outputs)
    }

    @Test
    fun systemBackClosesSearch() {
        search()

        assertTrue(back.back())

        assertEquals(listOf<SearchComponent.Output>(SearchComponent.Output.Close), outputs)
    }

    @Test
    fun openingAResultKeepsTheTypedQueryInRecent() {
        val search = search()
        search.onQueryChanged("sa")

        search.onChatClicked(ChatId(3))

        assertEquals(listOf("sa"), recents.items.value)
        assertEquals(listOf<SearchComponent.Output>(SearchComponent.Output.OpenChat(ChatId(3))), outputs)
    }

    @Test
    fun aNearbyTapWithNothingTypedSavesNothing() {
        val search = search()

        search.onChatClicked(ChatId(1))

        assertEquals(emptyList(), recents.items.value)
    }

    @Test
    fun thePlaceholderFollowsWhereSearchWasOpened() {
        assertEquals(SearchComponent.Origin.People, search().model.value.origin)
    }
}
