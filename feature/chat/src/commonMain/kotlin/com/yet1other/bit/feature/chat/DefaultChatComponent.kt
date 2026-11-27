package com.yet1other.bit.feature.chat

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.operator.map
import com.arkivanov.mvikotlin.core.instancekeeper.getStore
import com.yet1other.bit.common.decompose.asValue
import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.feature.chat.mapper.toModel
import com.yet1other.bit.feature.chat.store.ChatStore
import com.yet1other.bit.feature.chat.store.ChatStoreFactory
import dev.zacsweers.metro.Inject
import kotlinx.datetime.TimeZone

internal class DefaultChatComponent(
    componentContext: ComponentContext,
    storeFactory: ChatStoreFactory,
    chat: ChatId,
    private val onBack: () -> Unit,
) : ChatComponent, ComponentContext by componentContext {

    private val store = instanceKeeper.getStore { storeFactory.create(chat) }
    private val zone = TimeZone.currentSystemDefault()

    override val model: Value<ChatComponent.Model> = store.asValue().map { it.toModel(zone) }

    override fun onTextChanged(text: String) = store.accept(ChatStore.Intent.ChangeText(text))

    override fun onSendClicked() = store.accept(ChatStore.Intent.Send)

    override fun onBackClicked() = onBack()
}

@Inject
internal class DefaultChatComponentFactory(
    private val storeFactory: ChatStoreFactory,
) : ChatComponent.Factory {
    override fun invoke(componentContext: ComponentContext, chat: ChatId, onBack: () -> Unit): ChatComponent =
        DefaultChatComponent(componentContext, storeFactory, chat, onBack)
}
