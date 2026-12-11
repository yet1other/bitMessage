package com.yet1other.bit.feature.tab.main.tab

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.router.panels.ChildPanelsMode
import com.arkivanov.decompose.router.slot.ChildSlot
import com.arkivanov.decompose.router.slot.SlotNavigation
import com.arkivanov.decompose.router.slot.activate
import com.arkivanov.decompose.router.slot.childSlot
import com.arkivanov.decompose.router.slot.dismiss
import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.router.stack.StackNavigation
import com.arkivanov.decompose.router.stack.bringToFront
import com.arkivanov.decompose.router.stack.childStack
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.instancekeeper.getOrCreate
import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.feature.tab.main.panel.chats.ChatsPanelComponent
import com.yet1other.bit.feature.tab.main.panel.people.PeoplePanelComponent
import com.yet1other.bit.feature.tab.main.panel.settings.SettingsPanelComponent
import com.yet1other.bit.feature.tab.main.search.InMemoryRecentSearches
import com.yet1other.bit.feature.tab.main.search.SearchComponent
import com.yet1other.bit.feature.tab.main.tab.TabComponent.MainChild
import com.yet1other.bit.feature.tab.outbox.OutboxComponent
import dev.zacsweers.metro.Inject
import kotlinx.serialization.Serializable

internal class DefaultTabComponent(
    componentContext: ComponentContext,
    private val factories: TabFactories,
) : TabComponent, ComponentContext by componentContext {

    private val navigation = StackNavigation<Config>()

    /** The last mode the UI set; a tab created later starts with it. */
    private var panelsMode = ChildPanelsMode.SINGLE

    override val childStack: Value<ChildStack<*, MainChild>> = childStack(
        source = navigation,
        serializer = Config.serializer(),
        initialConfiguration = Config.Chats,
        handleBackButton = true,
        childFactory = ::child,
    )

    private val searchNavigation = SlotNavigation<SearchConfig>()

    /** Recent queries outlive one open search; they go with the tabs (and so with an Emergency wipe). */
    private val recents = instanceKeeper.getOrCreate { InMemoryRecentSearches() }

    /** The search page registers its own back callback, so the gesture's progress can drive the shrink. */
    override val searchSlot: Value<ChildSlot<*, SearchComponent>> = childSlot(
        source = searchNavigation,
        serializer = SearchConfig.serializer(),
        key = "search",
        handleBackButton = false,
    ) { config, context -> factories.search(context, config.origin, recents, ::onSearchOutput) }

    /** No Outbox in the domain until M4, so no badge. */
    override val model: Value<TabComponent.Model> = MutableValue(TabComponent.Model(outboxFailed = 0))

    private fun child(config: Config, context: ComponentContext): MainChild =
        when (config) {
            Config.Chats -> MainChild.ChatsChild(factories.chats(context))
            Config.People -> MainChild.PeopleChild(factories.people(context, ::onPeopleOutput))
            Config.Outbox -> MainChild.OutboxChild(factories.outbox(context))
            Config.Settings -> MainChild.SettingsChild(factories.settings(context))
        }.also { it.setPanelsMode(panelsMode) }

    private fun onPeopleOutput(output: PeoplePanelComponent.Output) {
        when (output) {
            is PeoplePanelComponent.Output.OpenChat -> openChat(output.chat)
        }
    }

    private fun onSearchOutput(output: SearchComponent.Output) {
        searchNavigation.dismiss()
        when (output) {
            // Search closes under the chat, so back from the chat lands on the tab, not on search.
            is SearchComponent.Output.OpenChat -> openChat(output.id)
            SearchComponent.Output.Close -> Unit
        }
    }

    override fun openSearch(origin: SearchComponent.Origin) = searchNavigation.activate(SearchConfig(origin))

    override fun openChats() = navigation.bringToFront(Config.Chats)

    override fun openPeople() = navigation.bringToFront(Config.People)

    override fun openOutbox() = navigation.bringToFront(Config.Outbox)

    override fun openSettings() = navigation.bringToFront(Config.Settings)

    override fun openChat(id: ChatId) {
        navigation.bringToFront(Config.Chats) {
            childStack.value.items
                .firstNotNullOfOrNull { it.instance as? MainChild.ChatsChild }
                ?.component
                ?.openChat(id)
        }
    }

    override fun setPanelsMode(mode: ChildPanelsMode) {
        panelsMode = mode
        childStack.value.items.forEach { it.instance.setPanelsMode(mode) }
    }

    private fun MainChild.setPanelsMode(mode: ChildPanelsMode) =
        when (this) {
            is MainChild.ChatsChild -> component.setMode(mode)
            is MainChild.PeopleChild -> component.setMode(mode)
            is MainChild.SettingsChild -> component.setMode(mode)
            is MainChild.OutboxChild -> Unit
        }

    @Serializable
    private data class SearchConfig(val origin: SearchComponent.Origin)

    @Serializable
    private sealed interface Config {
        @Serializable
        data object Chats : Config

        @Serializable
        data object People : Config

        @Serializable
        data object Outbox : Config

        @Serializable
        data object Settings : Config
    }
}

/** The tabs' factories (Metro wires each). */
@Inject
internal class TabFactories(
    val chats: ChatsPanelComponent.Factory,
    val people: PeoplePanelComponent.Factory,
    val outbox: OutboxComponent.Factory,
    val settings: SettingsPanelComponent.Factory,
    val search: SearchComponent.Factory,
)

@Inject
internal class DefaultTabComponentFactory(
    private val factories: TabFactories,
) : TabComponent.Factory {
    override fun invoke(componentContext: ComponentContext): TabComponent =
        DefaultTabComponent(componentContext, factories)
}
