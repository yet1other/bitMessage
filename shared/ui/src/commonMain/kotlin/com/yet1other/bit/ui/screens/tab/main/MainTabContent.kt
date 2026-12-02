package com.yet1other.bit.ui.screens.tab.main

import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldValue
import androidx.compose.material3.adaptive.navigationsuite.rememberNavigationSuiteScaffoldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.window.core.layout.WindowSizeClass
import com.arkivanov.decompose.extensions.compose.stack.Children
import com.arkivanov.decompose.extensions.compose.stack.animation.fade
import com.arkivanov.decompose.extensions.compose.stack.animation.stackAnimation
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.arkivanov.decompose.router.panels.ChildPanels
import com.arkivanov.decompose.router.panels.ChildPanelsMode
import com.yet1other.bit.feature.tab.main.tab.TabComponent
import com.yet1other.bit.feature.tab.main.tab.TabComponent.MainChild
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.ic_chat
import com.yet1other.bit.resources.ic_outbox
import com.yet1other.bit.resources.ic_people
import com.yet1other.bit.resources.ic_settings
import com.yet1other.bit.resources.tab_chats
import com.yet1other.bit.resources.tab_outbox
import com.yet1other.bit.resources.tab_people
import com.yet1other.bit.resources.tab_settings
import com.yet1other.bit.ui.screens.tab.chats.ChatsPanelContent
import com.yet1other.bit.ui.screens.tab.outbox.OutboxContent
import com.yet1other.bit.ui.screens.tab.people.PeopleContent
import com.yet1other.bit.ui.screens.tab.settings.SettingsPanelContent
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * The tabs in Material's [NavigationSuiteScaffold], which picks and sizes the navigation from the window: a bar
 * when compact, a rail when wider. From expanded width the tabs show list and details side by side (passed to
 * the component as the panels mode).
 *
 * On one pane an open chat or subpage takes the whole screen, so the navigation hides while it is shown.
 */
@Composable
fun MainTabContent(component: TabComponent, modifier: Modifier = Modifier) {
    val twoPanes = currentWindowAdaptiveInfoV2().windowSizeClass
        .isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)
    LaunchedEffect(component, twoPanes) {
        component.setPanelsMode(if (twoPanes) ChildPanelsMode.DUAL else ChildPanelsMode.SINGLE)
    }

    val stack by component.childStack.subscribeAsState()
    val active = stack.active.instance
    val selected = active.tab

    val navigation = rememberNavigationSuiteScaffoldState()
    val detailsOnly = active.showsDetailsOnly()
    LaunchedEffect(navigation, detailsOnly) {
        if (detailsOnly) navigation.hide() else navigation.show()
    }

    NavigationSuiteScaffold(
        navigationSuiteItems = {
            Tab.entries.forEach { tab ->
                item(
                    selected = tab == selected,
                    onClick = { component.open(tab) },
                    icon = { Icon(painterResource(tab.icon), null) },
                    label = { Text(stringResource(tab.label)) },
                )
            }
        },
        modifier = modifier,
        state = navigation,
    ) {
        Children(stack = component.childStack, animation = stackAnimation(fade())) { child ->
            when (val instance = child.instance) {
                is MainChild.ChatsChild -> ChatsPanelContent(instance.component)
                is MainChild.PeopleChild -> PeopleContent(instance.component)
                is MainChild.OutboxChild -> OutboxContent(instance.component)
                is MainChild.SettingsChild -> SettingsPanelContent(instance.component)
            }
        }
    }
}

private enum class Tab(val icon: DrawableResource, val label: StringResource) {
    Chats(Res.drawable.ic_chat, Res.string.tab_chats),
    People(Res.drawable.ic_people, Res.string.tab_people),
    Outbox(Res.drawable.ic_outbox, Res.string.tab_outbox),
    Settings(Res.drawable.ic_settings, Res.string.tab_settings),
}

private val MainChild.tab: Tab
    get() = when (this) {
        is MainChild.ChatsChild -> Tab.Chats
        is MainChild.PeopleChild -> Tab.People
        is MainChild.OutboxChild -> Tab.Outbox
        is MainChild.SettingsChild -> Tab.Settings
    }

private fun TabComponent.open(tab: Tab) = when (tab) {
    Tab.Chats -> openChats()
    Tab.People -> openPeople()
    Tab.Outbox -> openOutbox()
    Tab.Settings -> openSettings()
}

/** True while this tab shows its details alone (one pane), covering the list and the navigation. */
@Composable
private fun MainChild.showsDetailsOnly(): Boolean =
    when (this) {
        is MainChild.ChatsChild -> component.panels.subscribeAsState().value.detailsOnly
        is MainChild.SettingsChild -> component.panels.subscribeAsState().value.detailsOnly
        is MainChild.PeopleChild, is MainChild.OutboxChild -> false
    }

private val ChildPanels<*, *, *, *, *, *>.detailsOnly: Boolean
    get() = mode == ChildPanelsMode.SINGLE && details != null
