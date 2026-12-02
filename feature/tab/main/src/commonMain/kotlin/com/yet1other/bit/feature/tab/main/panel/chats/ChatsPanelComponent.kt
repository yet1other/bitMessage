package com.yet1other.bit.feature.tab.main.panel.chats

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.router.panels.ChildPanels
import com.arkivanov.decompose.router.panels.ChildPanelsMode
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.backhandler.BackHandlerOwner
import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.feature.chat.ChatComponent
import com.yet1other.bit.feature.tab.chats.ChatsComponent

/**
 * The Chats tab: the chat list (C2) and the open chat (C3). In [ChildPanelsMode.SINGLE] the chat covers the
 * list; in [ChildPanelsMode.DUAL] they are side by side. [backHandler] drives the back gesture animation.
 */
interface ChatsPanelComponent : BackHandlerOwner {
    val panels: Value<ChildPanels<*, ChatsComponent, *, Details, Nothing, Nothing>>

    fun setMode(mode: ChildPanelsMode)

    /** Closes the open chat. */
    fun onBackClicked()

    /** The open chat; [id] lets the list mark it when both are shown. */
    class Details(val id: ChatId, val component: ChatComponent)

    fun interface Factory {
        operator fun invoke(componentContext: ComponentContext): ChatsPanelComponent
    }
}
