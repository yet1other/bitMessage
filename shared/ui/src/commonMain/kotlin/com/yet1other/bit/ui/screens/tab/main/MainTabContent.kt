package com.yet1other.bit.ui.screens.tab.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Badge
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.rememberNavigationSuiteScaffoldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import com.arkivanov.decompose.extensions.compose.stack.Children
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.arkivanov.decompose.router.panels.ChildPanels
import com.arkivanov.decompose.router.panels.ChildPanelsMode
import com.yet1other.bit.feature.tab.main.tab.TabComponent
import com.yet1other.bit.feature.tab.main.tab.TabComponent.MainChild
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.ic_chat
import com.yet1other.bit.resources.ic_chat_filled
import com.yet1other.bit.resources.ic_outbox
import com.yet1other.bit.resources.ic_outbox_filled
import com.yet1other.bit.resources.ic_person
import com.yet1other.bit.resources.ic_person_filled
import com.yet1other.bit.resources.ic_settings
import com.yet1other.bit.resources.ic_settings_filled
import com.yet1other.bit.resources.outbox_failed
import com.yet1other.bit.resources.tab_chats
import com.yet1other.bit.resources.tab_outbox
import com.yet1other.bit.resources.tab_people
import com.yet1other.bit.resources.tab_settings
import com.yet1other.bit.ui.screens.tab.chats.ChatsPanelContent
import com.yet1other.bit.ui.screens.tab.outbox.OutboxContent
import com.yet1other.bit.ui.screens.tab.people.PeoplePanelContent
import com.yet1other.bit.ui.screens.tab.settings.SettingsPanelContent
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The tabs in Material's [NavigationSuiteScaffold], which picks the navigation from the window: a bar when compact,
 * a rail from 600 dp. From expanded width (840 dp) the tabs show list and details side by side (passed to the
 * component as the panels mode). Tabs switch instantly. The selected tab's icon is filled; the Outbox tab carries
 * the failed count as a badge ("Outbox, 1 failed"). Labels stop growing at 150 % so the bar keeps its shape.
 *
 * On one pane an open chat, profile or subpage (and the Archived page) takes the whole screen, so the navigation
 * hides while it is shown.
 */
@Composable
fun MainTabContent(component: TabComponent, modifier: Modifier = Modifier) {
    val twoPanes = currentWindowAdaptiveInfoV2().windowSizeClass
        .isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)
    LaunchedEffect(component, twoPanes) {
        component.setPanelsMode(if (twoPanes) ChildPanelsMode.DUAL else ChildPanelsMode.SINGLE)
    }

    val stack by component.childStack.subscribeAsState()
    val model by component.model.subscribeAsState()
    val active = stack.active.instance
    val selected = active.tab

    val navigation = rememberNavigationSuiteScaffoldState()
    val detailsOnly = active.showsDetailsOnly()
    LaunchedEffect(navigation, detailsOnly) {
        if (detailsOnly) navigation.hide() else navigation.show()
    }

    val failed = model.outboxFailed
    val failedLabel = if (failed > 0) pluralStringResource(Res.plurals.outbox_failed, failed, failed) else null
    val density = LocalDensity.current
    val labelDensity = Density(density.density, density.fontScale.coerceAtMost(MaxLabelFontScale))

    NavigationSuiteScaffold(
        navigationSuiteItems = {
            Tab.entries.forEach { tab ->
                val isSelected = tab == selected
                item(
                    selected = isSelected,
                    onClick = { component.open(tab) },
                    icon = {
                        Icon(painterResource(if (isSelected) tab.selectedIcon else tab.icon), contentDescription = null)
                    },
                    label = {
                        CompositionLocalProvider(LocalDensity provides labelDensity) {
                            Text(stringResource(tab.label), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    },
                    badge = if (tab == Tab.Outbox && failedLabel != null) {
                        {
                            Badge(Modifier.clearAndSetSemantics { contentDescription = failedLabel }) {
                                Text(failed.toString())
                            }
                        }
                    } else {
                        null
                    },
                )
            }
        },
        modifier = modifier,
        state = navigation,
    ) {
        Box(Modifier.fillMaxSize().consumeInsetsBelow()) {
            Children(stack = component.childStack) { child ->
                when (val instance = child.instance) {
                    is MainChild.ChatsChild -> ChatsPanelContent(instance.component)
                    is MainChild.PeopleChild -> PeoplePanelContent(instance.component)
                    is MainChild.OutboxChild -> OutboxContent(instance.component)
                    is MainChild.SettingsChild -> SettingsPanelContent(instance.component)
                }
            }
        }
    }
}

/**
 * The tabs pad themselves with `WindowInsets.safeDrawing`, keyboard included. Under the bottom navigation bar the
 * keyboard's height counts from the window's bottom, while the tab ends above the bar, so a tab with the keyboard
 * open (searching chats) padded the bar's height too much. Everything between this content's bottom edge and the
 * window's bottom is marked consumed, so the keyboard only pads what it really covers. Zero with the rail or with
 * the navigation hidden.
 */
@Composable
private fun Modifier.consumeInsetsBelow(): Modifier {
    val density = LocalDensity.current
    var below by remember { mutableStateOf(0.dp) }
    return this
        .onGloballyPositioned { coordinates ->
            val window = coordinates.findRootCoordinates().size.height
            val bottom = coordinates.positionInRoot().y + coordinates.size.height
            below = with(density) { (window - bottom).coerceAtLeast(0f).toDp() }
        }
        .consumeWindowInsets(PaddingValues(bottom = below))
}

/** Android caps navigation labels at 150 % (design: Nav); the icons and the bar keep their size. */
private const val MaxLabelFontScale = 1.5f

private enum class Tab(val icon: DrawableResource, val selectedIcon: DrawableResource, val label: StringResource) {
    Chats(Res.drawable.ic_chat, Res.drawable.ic_chat_filled, Res.string.tab_chats),
    People(Res.drawable.ic_person, Res.drawable.ic_person_filled, Res.string.tab_people),
    Outbox(Res.drawable.ic_outbox, Res.drawable.ic_outbox_filled, Res.string.tab_outbox),
    Settings(Res.drawable.ic_settings, Res.drawable.ic_settings_filled, Res.string.tab_settings),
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
        is MainChild.ChatsChild -> {
            val panels by component.panels.subscribeAsState()
            val page by panels.main.instance.pageSlot.subscribeAsState()
            panels.detailsOnly || (panels.mode == ChildPanelsMode.SINGLE && page.child != null)
        }
        is MainChild.PeopleChild -> component.panels.subscribeAsState().value.detailsOnly
        is MainChild.SettingsChild -> component.panels.subscribeAsState().value.detailsOnly
        is MainChild.OutboxChild -> false
    }

private val ChildPanels<*, *, *, *, *, *>.detailsOnly: Boolean
    get() = mode == ChildPanelsMode.SINGLE && (details != null || extra != null)
