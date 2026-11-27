package com.yet1other.bit.feature.root

import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.feature.chat.PreviewChatComponent
import com.yet1other.bit.feature.home.HomeComponent
import com.yet1other.bit.feature.home.PreviewHomeComponent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class RootComponentTest {

    @Test
    fun startsOnHomeOpensAChatAndGoesBack() {
        var homeOutput: ((HomeComponent.Output) -> Unit)? = null
        val opened = mutableListOf<ChatId>()
        val root = DefaultRootComponentFactory(
            homeFactory = { _, onOutput -> homeOutput = onOutput; PreviewHomeComponent() },
            chatFactory = { _, chat, _ -> opened += chat; PreviewChatComponent() },
        )(DefaultComponentContext(LifecycleRegistry()))

        assertIs<RootComponent.Child.Home>(root.stack.value.active.instance)

        homeOutput!!(HomeComponent.Output.OpenChat(ChatId(5)))
        assertIs<RootComponent.Child.Chat>(root.stack.value.active.instance)
        assertEquals(listOf(ChatId(5)), opened)

        root.onBack()
        assertIs<RootComponent.Child.Home>(root.stack.value.active.instance)
    }
}
