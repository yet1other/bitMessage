package com.yet1other.bit.feature.tab.main.tab

import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.decompose.router.panels.ChildPanelsMode
import com.arkivanov.essenty.backhandler.BackDispatcher
import com.arkivanov.essenty.backhandler.BackHandler
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.resume
import com.yet1other.bit.feature.tab.main.panel.chats.ChatsPanelComponent
import com.yet1other.bit.feature.tab.main.panel.settings.SettingsPanelComponent
import com.yet1other.bit.feature.tab.outbox.PreviewOutboxComponent
import com.yet1other.bit.feature.tab.people.PreviewPeopleComponent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class TabComponentTest {

    private val back = BackDispatcher()
    private val modes = mutableMapOf<String, ChildPanelsMode>()

    private fun tabs(): TabComponent {
        val lifecycle = LifecycleRegistry().apply { resume() }
        return DefaultTabComponentFactory(
            TabFactories(
                chats = { FakeChats { modes["chats"] = it } },
                people = { PreviewPeopleComponent() },
                outbox = { PreviewOutboxComponent() },
                settings = { FakeSettings { modes["settings"] = it } },
            ),
        )(DefaultComponentContext(lifecycle, backHandler = back))
    }

    @Test
    fun startsOnChatsAndBackReturnsToTheTabShownBefore() {
        val tabs = tabs()
        assertIs<TabComponent.MainChild.ChatsChild>(tabs.childStack.value.active.instance)
        assertFalse(back.back(), "nothing to go back to on the first tab")

        tabs.openSettings()
        assertIs<TabComponent.MainChild.SettingsChild>(tabs.childStack.value.active.instance)
        tabs.openOutbox()
        assertIs<TabComponent.MainChild.OutboxChild>(tabs.childStack.value.active.instance)

        assertTrue(back.back())
        assertIs<TabComponent.MainChild.SettingsChild>(tabs.childStack.value.active.instance)
    }

    @Test
    fun aTabOpenedAgainKeepsItsComponent() {
        val tabs = tabs()
        val chats = (tabs.childStack.value.active.instance as TabComponent.MainChild.ChatsChild).component
        tabs.openPeople()
        tabs.openChats()

        assertEquals(chats, (tabs.childStack.value.active.instance as TabComponent.MainChild.ChatsChild).component)
        assertEquals(2, tabs.childStack.value.items.size)
    }

    @Test
    fun thePanelsModeReachesEveryTabWithDetailsAndLaterOnes() {
        val tabs = tabs()
        assertEquals(ChildPanelsMode.SINGLE, modes["chats"])

        tabs.setPanelsMode(ChildPanelsMode.DUAL)
        assertEquals(ChildPanelsMode.DUAL, modes["chats"])

        tabs.openSettings()
        assertEquals(ChildPanelsMode.DUAL, modes["settings"], "a tab created later starts in the current mode")

        tabs.setPanelsMode(ChildPanelsMode.SINGLE)
        assertEquals(ChildPanelsMode.SINGLE, modes["chats"], "a tab in the back stack follows too")
        assertEquals(ChildPanelsMode.SINGLE, modes["settings"])
    }

    private class FakeChats(private val onMode: (ChildPanelsMode) -> Unit) : ChatsPanelComponent {
        override val panels get() = error("unused")
        override val backHandler: BackHandler = BackDispatcher()
        override fun setMode(mode: ChildPanelsMode) = onMode(mode)
        override fun onBackClicked() = Unit
    }

    private class FakeSettings(private val onMode: (ChildPanelsMode) -> Unit) : SettingsPanelComponent {
        override val panels get() = error("unused")
        override val backHandler: BackHandler = BackDispatcher()
        override fun setMode(mode: ChildPanelsMode) = onMode(mode)
        override fun onBackClicked() = Unit
    }
}
