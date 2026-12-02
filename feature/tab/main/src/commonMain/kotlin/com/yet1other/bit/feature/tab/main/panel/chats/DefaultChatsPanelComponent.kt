package com.yet1other.bit.feature.tab.main.panel.chats

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.router.panels.ChildPanels
import com.arkivanov.decompose.router.panels.ChildPanelsMode
import com.arkivanov.decompose.router.panels.Panels
import com.arkivanov.decompose.router.panels.PanelsNavigation
import com.arkivanov.decompose.router.panels.activateDetails
import com.arkivanov.decompose.router.panels.childPanels
import com.arkivanov.decompose.router.panels.dismissDetails
import com.arkivanov.decompose.router.panels.setMode
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.feature.chat.ChatComponent
import com.yet1other.bit.feature.tab.chats.ChatsComponent
import dev.zacsweers.metro.Inject
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.serializer

internal class DefaultChatsPanelComponent(
    componentContext: ComponentContext,
    private val chats: ChatsComponent.Factory,
    private val chat: ChatComponent.Factory,
) : ChatsPanelComponent, ComponentContext by componentContext {

    private val navigation = PanelsNavigation<Unit, ChatConfig, Nothing>()

    override val panels: Value<ChildPanels<*, ChatsComponent, *, ChatsPanelComponent.Details, Nothing, Nothing>> =
        childPanels(
            source = navigation,
            serializers = Unit.serializer() to ChatConfig.serializer(),
            initialPanels = { Panels(main = Unit) },
            handleBackButton = true,
            mainFactory = { _, context -> chats(context, ::onChatsOutput) },
            detailsFactory = { config, context ->
                val id = ChatId(config.chatId)
                ChatsPanelComponent.Details(id, chat(context, id, onBack = ::onBackClicked))
            },
        )

    private fun onChatsOutput(output: ChatsComponent.Output) {
        when (output) {
            is ChatsComponent.Output.OpenChat -> navigation.activateDetails(ChatConfig(output.id.value))
        }
    }

    override fun setMode(mode: ChildPanelsMode) = navigation.setMode(mode)

    override fun onBackClicked() = navigation.dismissDetails()

    @Serializable
    private data class ChatConfig(val chatId: Long)
}

@Inject
internal class DefaultChatsPanelComponentFactory(
    private val chats: ChatsComponent.Factory,
    private val chat: ChatComponent.Factory,
) : ChatsPanelComponent.Factory {
    override fun invoke(componentContext: ComponentContext): ChatsPanelComponent =
        DefaultChatsPanelComponent(componentContext, chats, chat)
}
