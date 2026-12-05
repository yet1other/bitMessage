package com.yet1other.bit.feature.tab.people

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.domain.chat.ChatId
import dev.zacsweers.metro.Inject

/** No people API until M3: the honest empty state, with nothing to search, scan or refresh. */
internal class DefaultPeopleComponent(
    componentContext: ComponentContext,
    private val onOutput: (PeopleComponent.Output) -> Unit,
) : PeopleComponent, ComponentContext by componentContext {

    override val model: Value<PeopleComponent.Model> = MutableValue(
        PeopleComponent.Model(
            query = "",
            sections = emptyList(),
            empty = true,
            canShowMyQrCode = false,
            canScanQrCode = false,
            canRefresh = false,
            refreshing = false,
        ),
    )

    override fun onSearchChanged(query: String) = Unit

    override fun onPersonClicked(chat: ChatId) = onOutput(PeopleComponent.Output.OpenProfile(chat))

    override fun onMyQrCodeClicked() = Unit

    override fun onScanQrCodeClicked() = Unit

    override fun onRefresh() = Unit
}

@Inject
internal class DefaultPeopleComponentFactory : PeopleComponent.Factory {
    override fun invoke(
        componentContext: ComponentContext,
        onOutput: (PeopleComponent.Output) -> Unit,
    ): PeopleComponent = DefaultPeopleComponent(componentContext, onOutput)
}
