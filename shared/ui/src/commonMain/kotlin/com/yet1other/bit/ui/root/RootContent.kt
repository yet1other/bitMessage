package com.yet1other.bit.ui.root

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.stack.Children
import com.arkivanov.decompose.extensions.compose.stack.animation.fade
import com.arkivanov.decompose.extensions.compose.stack.animation.plus
import com.arkivanov.decompose.extensions.compose.stack.animation.slide
import com.arkivanov.decompose.extensions.compose.stack.animation.stackAnimation
import com.yet1other.bit.feature.root.RootComponent
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.ic_chat
import com.yet1other.bit.resources.ic_settings
import com.yet1other.bit.resources.tab_chats
import com.yet1other.bit.resources.tab_settings
import com.yet1other.bit.resources.waiting_blocked
import com.yet1other.bit.ui.chat.ChatContent
import com.yet1other.bit.ui.home.HomeContent
import com.yet1other.bit.ui.onboarding.OnboardingContent
import com.yet1other.bit.ui.settings.SettingsContent
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun RootContent(component: RootComponent, modifier: Modifier = Modifier) {
    Children(
        stack = component.stack,
        modifier = modifier.fillMaxSize(),
        animation = stackAnimation(fade() + slide()),
    ) { child ->
        when (val instance = child.instance) {
            is RootComponent.Child.Waiting -> Waiting(instance.blocked)
            is RootComponent.Child.Onboarding -> OnboardingContent(instance.component)
            is RootComponent.Child.Home -> HomeContent(instance.component, bottomBar = {
                Tabs(RootComponent.Tab.Chats, component::onTabSelected)
            })
            is RootComponent.Child.Settings -> SettingsContent(instance.component, bottomBar = {
                Tabs(RootComponent.Tab.Settings, component::onTabSelected)
            })
            is RootComponent.Child.Chat -> ChatContent(instance.component)
        }
    }
}

/** The app tabs. M2 has Chats and Settings; People (M3) and Outbox (M4) join them later. */
@Composable
private fun Tabs(selected: RootComponent.Tab, onSelect: (RootComponent.Tab) -> Unit) {
    NavigationBar {
        NavigationBarItem(
            selected = selected == RootComponent.Tab.Chats,
            onClick = { onSelect(RootComponent.Tab.Chats) },
            icon = { Icon(painterResource(Res.drawable.ic_chat), null) },
            label = { Text(stringResource(Res.string.tab_chats)) },
        )
        NavigationBarItem(
            selected = selected == RootComponent.Tab.Settings,
            onClick = { onSelect(RootComponent.Tab.Settings) },
            icon = { Icon(painterResource(Res.drawable.ic_settings), null) },
            label = { Text(stringResource(Res.string.tab_settings)) },
        )
    }
}

@Composable
private fun Waiting(blocked: Boolean) {
    Surface(Modifier.fillMaxSize()) {
        if (blocked) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    stringResource(Res.string.waiting_blocked),
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(32.dp),
                )
            }
        }
    }
}
