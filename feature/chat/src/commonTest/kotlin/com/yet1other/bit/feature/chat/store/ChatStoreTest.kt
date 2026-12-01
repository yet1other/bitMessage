package com.yet1other.bit.feature.chat.store

import com.arkivanov.mvikotlin.core.utils.isAssertOnMainThreadEnabled
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.yet1other.bit.domain.chat.ChatHeader
import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.domain.chat.ChatMessage
import com.yet1other.bit.domain.chat.ChatRepository
import com.yet1other.bit.domain.chat.ChatSummary
import com.yet1other.bit.domain.chat.DeliveryStatus
import com.yet1other.bit.domain.chat.MessageKey
import com.yet1other.bit.domain.chat.SendResult
import com.yet1other.bit.feature.chat.mapper.toModel
import kotlinx.coroutines.CompletableDeferred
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
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class ChatStoreTest {

    private val messages = MutableStateFlow(emptyList<ChatMessage>())
    private var commit = CompletableDeferred<SendResult>()
    private val sent = mutableListOf<String>()
    private val repository = object : ChatRepository {
        override fun chats(): Flow<List<ChatSummary>> = emptyFlow()
        override fun chat(id: ChatId): Flow<ChatHeader?> = MutableStateFlow(ChatHeader(id, "3F2A", nearby = true, encrypted = true))
        override fun messages(id: ChatId): Flow<List<ChatMessage>> = messages
        override suspend fun sendText(chat: ChatId, text: String): SendResult {
            sent += text
            return commit.await()
        }
    }
    private lateinit var store: ChatStore

    @BeforeTest
    fun setUp() {
        isAssertOnMainThreadEnabled = false
        Dispatchers.setMain(UnconfinedTestDispatcher())
        store = ChatStoreFactory(DefaultStoreFactory(), repository).create(ChatId(1))
    }

    @AfterTest
    fun tearDown() {
        store.dispose()
        Dispatchers.resetMain()
        isAssertOnMainThreadEnabled = true
    }

    @Test
    fun theDraftStaysUntilTheCommitThenClears() {
        store.accept(ChatStore.Intent.ChangeText("hello"))
        assertTrue(store.state.toModel(TimeZone.UTC).canSend)

        store.accept(ChatStore.Intent.Send)
        assertEquals("hello", store.state.text, "not committed yet")
        assertFalse(store.state.toModel(TimeZone.UTC).canSend, "one send at a time")

        commit.complete(SendResult.Committed)
        assertEquals("", store.state.text)
        assertEquals(listOf("hello"), sent)
    }

    @Test
    fun aFailedCommitKeepsTheDraft() {
        store.accept(ChatStore.Intent.ChangeText("hello"))
        store.accept(ChatStore.Intent.Send)

        commit.complete(SendResult.NoSuchChat)

        assertEquals("hello", store.state.text)
        assertTrue(store.state.toModel(TimeZone.UTC).canSend)
    }

    @Test
    fun blankTextCannotBeSent() {
        store.accept(ChatStore.Intent.ChangeText("   "))
        store.accept(ChatStore.Intent.Send)

        assertEquals(emptyList(), sent)
    }

    @Test
    fun messagesKeepTheirOrderAndOwnStatus() {
        val at = Instant.parse("2026-11-27T14:04:00Z")
        messages.value = listOf(
            ChatMessage(MessageKey("a"), "hi", mine = false, status = null, at = at),
            ChatMessage(MessageKey("b"), "yo", mine = true, status = DeliveryStatus.Delivered, at = at),
        )

        val model = store.state.toModel(TimeZone.UTC)

        assertEquals("3F2A", model.peerCode)
        assertEquals(listOf(null, DeliveryStatus.Delivered), model.messages.map { it.status })
        assertEquals("14:04", model.messages[1].time)
    }
}
