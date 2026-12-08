package com.yet1other.bit.feature.chat

import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.backhandler.BackDispatcher
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.resume
import com.arkivanov.mvikotlin.core.utils.isAssertOnMainThreadEnabled
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.yet1other.bit.common.state.WallClock
import com.yet1other.bit.domain.chat.ChatHeader
import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.domain.chat.ChatMessage
import com.yet1other.bit.domain.chat.ChatRepository
import com.yet1other.bit.domain.chat.ChatSummary
import com.yet1other.bit.domain.chat.DeliveryStatus
import com.yet1other.bit.domain.chat.MessageKey
import com.yet1other.bit.domain.chat.SendResult
import com.yet1other.bit.feature.chat.menu.chat.ChatMenuComponent
import com.yet1other.bit.feature.chat.menu.chat.DefaultChatMenuComponentFactory
import com.yet1other.bit.feature.chat.menu.message.DefaultMessageMenuComponentFactory
import com.yet1other.bit.feature.chat.menu.message.MessageMenuComponent
import com.yet1other.bit.feature.chat.sheet.info.DefaultMessageInfoComponentFactory
import com.yet1other.bit.feature.chat.sheet.info.store.MessageInfoStoreFactory
import com.yet1other.bit.feature.chat.store.ChatStoreFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class ChatComponentTest {

    private val at = Instant.parse("2026-11-27T14:03:00Z")
    private val repository = object : ChatRepository {
        override fun chats(): Flow<List<ChatSummary>> = emptyFlow()
        override fun chat(id: ChatId): Flow<ChatHeader?> = MutableStateFlow(ChatHeader(id, "3F2A", nearby = true))
        override fun messages(id: ChatId): Flow<List<ChatMessage>> = MutableStateFlow(
            listOf(
                ChatMessage(MessageKey("a"), "Are you at the gate?", mine = false, status = null, at = at),
                ChatMessage(MessageKey("b"), "On my way", mine = true, status = DeliveryStatus.Sent, at = at),
            ),
        )
        override suspend fun sendText(chat: ChatId, text: String): SendResult = SendResult.Committed
    }
    private val back = BackDispatcher()
    private val lifecycle = LifecycleRegistry()
    private val outputs = mutableListOf<ChatComponent.Output>()

    @BeforeTest
    fun setUp() {
        isAssertOnMainThreadEnabled = false
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest
    fun tearDown() {
        lifecycle.destroy()
        Dispatchers.resetMain()
        isAssertOnMainThreadEnabled = true
    }

    private fun chat(): ChatComponent {
        val storeFactory = DefaultStoreFactory()
        val wallClock = WallClock { Instant.parse("2026-11-27T15:00:00Z").toEpochMilliseconds() }
        lifecycle.resume()
        return DefaultChatComponentFactory(
            storeFactory = ChatStoreFactory(storeFactory, repository),
            wallClock = wallClock,
            messageMenu = DefaultMessageMenuComponentFactory(),
            chatMenu = DefaultChatMenuComponentFactory(),
            messageInfo = DefaultMessageInfoComponentFactory(MessageInfoStoreFactory(storeFactory, repository), wallClock),
        )(DefaultComponentContext(lifecycle, backHandler = back), ChatId(1)) { outputs += it }
    }

    private fun ChatComponent.messageMenu(): MessageMenuComponent =
        assertIs<ChatComponent.Menu.Message>(menuSlot.value.child?.instance).component

    @Test
    fun aTapOpensTheMessageMenuWithWhatWorksToday() {
        val chat = chat()

        chat.onMessageClicked(MessageKey("b"))

        val menu = chat.messageMenu().model.value
        assertEquals(ChatComponent.Body.Text("On my way"), menu.bubble.body)
        assertTrue(menu.bubble.mine)
        assertEquals(
            listOf(
                MessageMenuComponent.MessageAction.Copy,
                MessageMenuComponent.MessageAction.Info,
                MessageMenuComponent.MessageAction.Select,
            ),
            menu.actions,
        )
        assertEquals(emptyList(), menu.reactions, "no reaction row before REACTION (M4)")
    }

    @Test
    fun infoClosesTheMenuAndOpensTheSheet() {
        val chat = chat()
        chat.onMessageClicked(MessageKey("b"))

        chat.messageMenu().onActionClicked(MessageMenuComponent.MessageAction.Info)

        assertNull(chat.menuSlot.value.child)
        val info = assertIs<ChatComponent.Sheet.Info>(chat.sheetSlot.value.child?.instance).component
        assertEquals(ChatComponent.Body.Text("On my way"), info.model.value.body)
        assertEquals(MessageStatus.Sent, info.model.value.status)

        info.onDismissed()
        assertNull(chat.sheetSlot.value.child)
    }

    @Test
    fun selectStartsSelectionAndBackEndsIt() {
        val chat = chat()
        chat.onMessageClicked(MessageKey("a"))

        chat.messageMenu().onActionClicked(MessageMenuComponent.MessageAction.Select)
        assertNull(chat.menuSlot.value.child)
        assertEquals(1, chat.model.value.selection?.count)

        chat.onMessageClicked(MessageKey("b"))
        assertEquals("Are you at the gate?\nOn my way", chat.model.value.selection?.copyText)

        assertTrue(back.back(), "back ends selection mode")
        assertNull(chat.model.value.selection)
        assertFalse(back.back(), "then back leaves the chat")
    }

    @Test
    fun aLongPressStartsSelectionWithoutTheMenu() {
        val chat = chat()

        chat.onMessageLongPressed(MessageKey("a"))

        assertNull(chat.menuSlot.value.child, "Telegram for Android: long press selects, the tap opens the menu")
        assertEquals(1, chat.model.value.selection?.count)

        chat.onMessageLongPressed(MessageKey("b"))
        assertEquals(2, chat.model.value.selection?.count)
        chat.onMessageLongPressed(MessageKey("b"))
        assertEquals(1, chat.model.value.selection?.count, "a second long press toggles it off")
    }

    @Test
    fun aTapWhileSelectingTogglesInsteadOfOpeningTheMenu() {
        val chat = chat()
        chat.onMessageLongPressed(MessageKey("a"))

        chat.onMessageClicked(MessageKey("b"))

        assertNull(chat.menuSlot.value.child)
        assertEquals(2, chat.model.value.selection?.count)
    }

    @Test
    fun copyEndsSelection() {
        val chat = chat()
        chat.onMessageLongPressed(MessageKey("a"))

        chat.onSelectionActionClicked(ChatComponent.SelectionAction.Copy)

        assertNull(chat.model.value.selection)
    }

    @Test
    fun theTitleAndViewProfileOpenTheProfile() {
        val chat = chat()

        chat.onTitleClicked()
        chat.onMoreClicked()
        val menu = assertIs<ChatComponent.Menu.Chat>(chat.menuSlot.value.child?.instance).component
        assertEquals(listOf(ChatMenuComponent.ChatMenuItem.ViewProfile), menu.model.value.items)
        menu.onItemClicked(ChatMenuComponent.ChatMenuItem.ViewProfile)

        assertNull(chat.menuSlot.value.child)
        assertEquals(listOf<ChatComponent.Output>(ChatComponent.Output.OpenProfile(ChatId(1)), ChatComponent.Output.OpenProfile(ChatId(1))), outputs)
    }

    @Test
    fun backLeavesTheChatAndBackPressClosesTheMenuFirst() {
        val chat = chat()
        chat.onMoreClicked()

        assertTrue(back.back(), "the menu closes")
        assertNull(chat.menuSlot.value.child)

        chat.onBackClicked()
        assertEquals(listOf<ChatComponent.Output>(ChatComponent.Output.Back), outputs)
    }

    @Test
    fun theDefaultHasNoDialogOrRecorder() {
        val chat = chat()
        chat.onMicPressed()

        assertNull(chat.dialogSlot.value.child)
        assertNull(chat.recorderSlot.value.child)
        assertEquals(ChatComponent.Voice.NotAvailable, chat.model.value.composer.voice)
    }
}
