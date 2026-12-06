package com.yet1other.bit.feature.tab.main.panel.chats

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.router.panels.ChildPanels
import com.arkivanov.decompose.router.panels.ChildPanelsMode
import com.arkivanov.decompose.router.panels.Panels
import com.arkivanov.decompose.router.panels.PanelsNavigation
import com.arkivanov.decompose.router.panels.childPanels
import com.arkivanov.decompose.router.panels.setMode
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.feature.chat.ChatComponent
import com.yet1other.bit.feature.profile.ProfileComponent
import com.yet1other.bit.feature.tab.chats.ChatsComponent
import com.yet1other.bit.feature.tab.main.panel.chats.ChatsPanelComponent.Details
import com.yet1other.bit.feature.tab.main.panel.chats.ChatsPanelComponent.Extra
import dev.zacsweers.metro.Inject
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.serializer

internal class DefaultChatsPanelComponent(
    componentContext: ComponentContext,
    private val chats: ChatsComponent.Factory,
    private val chat: ChatComponent.Factory,
    private val profile: ProfileComponent.Factory,
) : ChatsPanelComponent, ComponentContext by componentContext {

    private val navigation = PanelsNavigation<Unit, ChatConfig, ProfileConfig>()

    override val panels: Value<ChildPanels<*, ChatsComponent, *, Details, *, Extra>> =
        childPanels(
            source = navigation,
            serializers = Triple(Unit.serializer(), ChatConfig.serializer(), ProfileConfig.serializer()),
            initialPanels = { Panels(main = Unit) },
            handleBackButton = true,
            mainFactory = { _, context -> chats(context, ::onChatsOutput) },
            detailsFactory = { config, context ->
                val id = ChatId(config.chatId)
                Details(id, chat(context, id, ::onChatOutput))
            },
            extraFactory = { config, context ->
                val id = ChatId(config.chatId)
                Extra(id, profile(context, id, ::onProfileOutput))
            },
        )

    private fun onChatsOutput(output: ChatsComponent.Output) {
        when (output) {
            is ChatsComponent.Output.OpenChat -> openChat(output.id)
        }
    }

    private fun onChatOutput(output: ChatComponent.Output) {
        when (output) {
            ChatComponent.Output.Back -> onBackClicked()
            is ChatComponent.Output.OpenProfile -> openProfile(output.chat)
        }
    }

    private fun onProfileOutput(output: ProfileComponent.Output) {
        when (output) {
            ProfileComponent.Output.Back -> navigate { it.copy(extra = null) }
            // "Message" on the profile: that chat, with the profile closed (often the chat it was opened from).
            is ProfileComponent.Output.OpenChat -> openChat(output.chat)
        }
    }

    override fun setMode(mode: ChildPanelsMode) = navigation.setMode(mode)

    override fun onBackClicked() =
        navigate { if (it.extra != null) it.copy(extra = null) else it.copy(details = null) }

    override fun openChat(id: ChatId) = navigate { it.copy(details = ChatConfig(id.value), extra = null) }

    override fun openProfile(chat: ChatId) = navigate { it.copy(extra = ProfileConfig(chat.value)) }

    private fun navigate(
        transform: (Panels<Unit, ChatConfig, ProfileConfig>) -> Panels<Unit, ChatConfig, ProfileConfig>,
    ) {
        navigation.navigate(transform) { _, _ -> }
    }

    @Serializable
    private data class ChatConfig(val chatId: Long)

    @Serializable
    private data class ProfileConfig(val chatId: Long)
}

@Inject
internal class DefaultChatsPanelComponentFactory(
    private val chats: ChatsComponent.Factory,
    private val chat: ChatComponent.Factory,
    private val profile: ProfileComponent.Factory,
) : ChatsPanelComponent.Factory {
    override fun invoke(componentContext: ComponentContext): ChatsPanelComponent =
        DefaultChatsPanelComponent(componentContext, chats, chat, profile)
}
