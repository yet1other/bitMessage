package com.yet1other.bit.feature.tab.main.tab

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.router.panels.ChildPanelsMode
import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.router.stack.StackNavigation
import com.arkivanov.decompose.router.stack.bringToFront
import com.arkivanov.decompose.router.stack.childStack
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.feature.tab.main.panel.chats.ChatsPanelComponent
import com.yet1other.bit.feature.tab.main.panel.settings.SettingsPanelComponent
import com.yet1other.bit.feature.tab.main.tab.TabComponent.MainChild
import com.yet1other.bit.feature.tab.outbox.OutboxComponent
import com.yet1other.bit.feature.tab.people.PeopleComponent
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

    private fun child(config: Config, context: ComponentContext): MainChild =
        when (config) {
            Config.Chats -> MainChild.ChatsChild(factories.chats(context))
            Config.People -> MainChild.PeopleChild(factories.people(context))
            Config.Outbox -> MainChild.OutboxChild(factories.outbox(context))
            Config.Settings -> MainChild.SettingsChild(factories.settings(context))
        }.also { it.setPanelsMode(panelsMode) }

    override fun openChats() = navigation.bringToFront(Config.Chats)

    override fun openPeople() = navigation.bringToFront(Config.People)

    override fun openOutbox() = navigation.bringToFront(Config.Outbox)

    override fun openSettings() = navigation.bringToFront(Config.Settings)

    override fun setPanelsMode(mode: ChildPanelsMode) {
        panelsMode = mode
        childStack.value.items.forEach { it.instance.setPanelsMode(mode) }
    }

    private fun MainChild.setPanelsMode(mode: ChildPanelsMode) =
        when (this) {
            is MainChild.ChatsChild -> component.setMode(mode)
            is MainChild.SettingsChild -> component.setMode(mode)
            is MainChild.PeopleChild, is MainChild.OutboxChild -> Unit
        }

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
    val people: PeopleComponent.Factory,
    val outbox: OutboxComponent.Factory,
    val settings: SettingsPanelComponent.Factory,
)

@Inject
internal class DefaultTabComponentFactory(
    private val factories: TabFactories,
) : TabComponent.Factory {
    override fun invoke(componentContext: ComponentContext): TabComponent =
        DefaultTabComponent(componentContext, factories)
}
