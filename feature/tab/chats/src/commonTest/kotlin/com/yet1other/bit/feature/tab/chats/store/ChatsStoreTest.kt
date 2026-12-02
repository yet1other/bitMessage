package com.yet1other.bit.feature.tab.chats.store

import com.arkivanov.mvikotlin.core.utils.isAssertOnMainThreadEnabled
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.yet1other.bit.domain.chat.ChatHeader
import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.domain.chat.ChatMessage
import com.yet1other.bit.domain.chat.ChatRepository
import com.yet1other.bit.domain.chat.ChatSummary
import com.yet1other.bit.domain.chat.DeliveryStatus
import com.yet1other.bit.domain.chat.LastMessage
import com.yet1other.bit.domain.chat.SendResult
import com.yet1other.bit.feature.tab.chats.mapper.toModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.TimeZone
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class ChatsStoreTest {

    private val chats = MutableStateFlow(emptyList<ChatSummary>())
    private val repository = object : ChatRepository {
        override fun chats(): Flow<List<ChatSummary>> = chats
        override fun chat(id: ChatId): Flow<ChatHeader?> = emptyFlow()
        override fun messages(id: ChatId): Flow<List<ChatMessage>> = emptyFlow()
        override suspend fun sendText(chat: ChatId, text: String) = SendResult.Committed
    }
    private lateinit var store: ChatsStore

    @BeforeTest
    fun setUp() {
        isAssertOnMainThreadEnabled = false
        Dispatchers.setMain(UnconfinedTestDispatcher())
        store = ChatsStoreFactory(DefaultStoreFactory(), repository).create()
    }

    @AfterTest
    fun tearDown() {
        store.dispose()
        Dispatchers.resetMain()
        isAssertOnMainThreadEnabled = true
    }

    @Test
    fun rowsFollowTheRepositoryWithTheOwnStatusAndTime() {
        val at = Instant.parse("2026-11-27T14:04:00Z")
        chats.value = listOf(
            ChatSummary(ChatId(1), "3F2A", nearby = true, LastMessage("hi", mine = true, DeliveryStatus.Sent, at), at),
            ChatSummary(ChatId(2), "91C0", nearby = false, lastMessage = null, lastActivity = at),
        )

        val rows = store.state.toModel(TimeZone.UTC).rows

        assertEquals(listOf("3F2A", "91C0"), rows.map { it.peerCode })
        assertEquals(DeliveryStatus.Sent, rows[0].status)
        assertEquals("14:04", rows[0].time)
        assertEquals(null, rows[1].preview)
    }

    @Test
    fun aMessageFromThePeerHasNoStatus() {
        val at = Instant.fromEpochMilliseconds(0)
        chats.value = listOf(ChatSummary(ChatId(1), "3F2A", true, LastMessage("yo", mine = false, null, at), at))

        assertEquals(null, store.state.toModel(TimeZone.UTC).rows.single().status)
    }
}
