package com.yet1other.bit.feature.tab.chats

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.operator.map
import com.arkivanov.mvikotlin.core.instancekeeper.getStore
import com.yet1other.bit.common.decompose.asValue
import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.feature.tab.chats.mapper.toModel
import com.yet1other.bit.feature.tab.chats.store.ChatsStoreFactory
import dev.zacsweers.metro.Inject
import kotlinx.datetime.TimeZone

internal class DefaultChatsComponent(
    componentContext: ComponentContext,
    storeFactory: ChatsStoreFactory,
    private val onOutput: (ChatsComponent.Output) -> Unit,
) : ChatsComponent, ComponentContext by componentContext {

    // Retained across configuration changes (instanceKeeper) and disposed with the component.
    private val store = instanceKeeper.getStore { storeFactory.create() }
    private val zone = TimeZone.currentSystemDefault()

    override val model: Value<ChatsComponent.Model> = store.asValue().map { it.toModel(zone) }

    override fun onChatClicked(id: ChatId) = onOutput(ChatsComponent.Output.OpenChat(id))
}

@Inject
internal class ChatsComponentFactory(
    private val storeFactory: ChatsStoreFactory,
) : ChatsComponent.Factory {
    override fun invoke(componentContext: ComponentContext, onOutput: (ChatsComponent.Output) -> Unit): ChatsComponent =
        DefaultChatsComponent(componentContext, storeFactory, onOutput)
}
