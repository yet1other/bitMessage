package com.yet1other.bit.feature.home

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.operator.map
import com.arkivanov.mvikotlin.core.instancekeeper.getStore
import com.yet1other.bit.common.decompose.asValue
import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.feature.home.mapper.toModel
import com.yet1other.bit.feature.home.store.HomeStoreFactory
import dev.zacsweers.metro.Inject
import kotlinx.datetime.TimeZone

internal class DefaultHomeComponent(
    componentContext: ComponentContext,
    storeFactory: HomeStoreFactory,
    private val onOutput: (HomeComponent.Output) -> Unit,
) : HomeComponent, ComponentContext by componentContext {

    // Retained across configuration changes (instanceKeeper) and disposed with the component.
    private val store = instanceKeeper.getStore { storeFactory.create() }
    private val zone = TimeZone.currentSystemDefault()

    override val model: Value<HomeComponent.Model> = store.asValue().map { it.toModel(zone) }

    override fun onChatClicked(id: ChatId) = onOutput(HomeComponent.Output.OpenChat(id))
}

@Inject
internal class DefaultHomeComponentFactory(
    private val storeFactory: HomeStoreFactory,
) : HomeComponent.Factory {
    override fun invoke(componentContext: ComponentContext, onOutput: (HomeComponent.Output) -> Unit): HomeComponent =
        DefaultHomeComponent(componentContext, storeFactory, onOutput)
}
