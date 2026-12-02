package com.yet1other.bit.feature.tab.main.tab

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.router.panels.ChildPanelsMode
import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.feature.tab.main.panel.chats.ChatsPanelComponent
import com.yet1other.bit.feature.tab.main.panel.settings.SettingsPanelComponent
import com.yet1other.bit.feature.tab.outbox.OutboxComponent
import com.yet1other.bit.feature.tab.people.PeopleComponent

/**
 * The app after onboarding: the Chats, People, Outbox and Settings tabs. A tab keeps its state (an open chat,
 * an open subpage) while another tab is shown; back returns to the tab shown before.
 */
interface TabComponent {
    val childStack: Value<ChildStack<*, MainChild>>

    fun openChats()

    fun openPeople()

    fun openOutbox()

    fun openSettings()

    /**
     * One pane, or list and details side by side. The UI sets it from the window width; every tab with
     * details follows it, the ones not shown too, so a tab never opens in the wrong layout.
     */
    fun setPanelsMode(mode: ChildPanelsMode)

    sealed class MainChild {
        class ChatsChild(val component: ChatsPanelComponent) : MainChild()
        class PeopleChild(val component: PeopleComponent) : MainChild()
        class OutboxChild(val component: OutboxComponent) : MainChild()
        class SettingsChild(val component: SettingsPanelComponent) : MainChild()
    }

    fun interface Factory {
        operator fun invoke(componentContext: ComponentContext): TabComponent
    }
}
