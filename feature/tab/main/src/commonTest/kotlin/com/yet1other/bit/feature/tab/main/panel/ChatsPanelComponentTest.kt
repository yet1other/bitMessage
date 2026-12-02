package com.yet1other.bit.feature.tab.main.panel

import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.decompose.router.panels.ChildPanelsMode
import com.arkivanov.essenty.backhandler.BackDispatcher
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.resume
import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.feature.chat.PreviewChatComponent
import com.yet1other.bit.feature.tab.chats.ChatsComponent
import com.yet1other.bit.feature.tab.chats.PreviewChatsComponent
import com.yet1other.bit.feature.tab.main.panel.chats.ChatsPanelComponent
import com.yet1other.bit.feature.tab.main.panel.chats.DefaultChatsPanelComponentFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChatsPanelComponentTest {

    private val back = BackDispatcher()
    private var chatsOutput: ((ChatsComponent.Output) -> Unit)? = null
    private var chatBack: (() -> Unit)? = null

    private fun panel(): ChatsPanelComponent =
        DefaultChatsPanelComponentFactory(
            chats = { _, onOutput -> chatsOutput = onOutput; PreviewChatsComponent() },
            chat = { _, _, onBack -> chatBack = onBack; PreviewChatComponent() },
        )(DefaultComponentContext(LifecycleRegistry().apply { resume() }, backHandler = back))

    @Test
    fun theListOpensAChatAndItsBackClosesIt() {
        val panel = panel()
        assertNull(panel.panels.value.details)

        chatsOutput!!(ChatsComponent.Output.OpenChat(ChatId(5)))
        assertEquals(ChatId(5), panel.panels.value.details?.instance?.id)

        chatsOutput!!(ChatsComponent.Output.OpenChat(ChatId(7)))
        assertEquals(ChatId(7), panel.panels.value.details?.instance?.id, "another chat replaces the open one")

        chatBack!!()
        assertNull(panel.panels.value.details)
    }

    @Test
    fun theBackGestureClosesTheChatOnOnePaneOnly() {
        val panel = panel()
        chatsOutput!!(ChatsComponent.Output.OpenChat(ChatId(5)))
        assertTrue(back.back())
        assertNull(panel.panels.value.details)

        panel.setMode(ChildPanelsMode.DUAL)
        chatsOutput!!(ChatsComponent.Output.OpenChat(ChatId(5)))
        assertFalse(back.back(), "side by side, back leaves the tab rather than closing the chat")
        assertEquals(ChatId(5), panel.panels.value.details?.instance?.id)
    }

    @Test
    fun theModeChangesKeepTheOpenChat() {
        val panel = panel()
        chatsOutput!!(ChatsComponent.Output.OpenChat(ChatId(5)))

        panel.setMode(ChildPanelsMode.DUAL)
        assertEquals(ChildPanelsMode.DUAL, panel.panels.value.mode)
        panel.setMode(ChildPanelsMode.SINGLE)
        assertEquals(ChatId(5), panel.panels.value.details?.instance?.id)
    }
}
