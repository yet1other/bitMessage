package com.yet1other.bit.feature.root

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.router.stack.StackNavigation
import com.arkivanov.decompose.router.stack.childStack
import com.arkivanov.decompose.router.stack.pop
import com.arkivanov.decompose.router.stack.pushNew
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.feature.chat.ChatComponent
import com.yet1other.bit.feature.home.HomeComponent
import dev.zacsweers.metro.Inject
import kotlinx.serialization.Serializable

internal class DefaultRootComponent(
    componentContext: ComponentContext,
    private val homeFactory: HomeComponent.Factory,
    private val chatFactory: ChatComponent.Factory,
) : RootComponent, ComponentContext by componentContext {

    private val navigation = StackNavigation<Config>()

    override val stack: Value<ChildStack<*, RootComponent.Child>> = childStack(
        source = navigation,
        serializer = Config.serializer(),
        initialConfiguration = Config.Home,
        handleBackButton = true,
        childFactory = ::child,
    )

    override fun onBack() = navigation.pop()

    private fun child(config: Config, context: ComponentContext): RootComponent.Child =
        when (config) {
            Config.Home -> RootComponent.Child.Home(homeFactory(context, ::onHomeOutput))
            is Config.Chat -> RootComponent.Child.Chat(chatFactory(context, ChatId(config.chatId), onBack = ::onBack))
        }

    private fun onHomeOutput(output: HomeComponent.Output) {
        when (output) {
            is HomeComponent.Output.OpenChat -> navigation.pushNew(Config.Chat(output.id.value))
        }
    }

    @Serializable
    private sealed interface Config {
        @Serializable
        data object Home : Config

        @Serializable
        data class Chat(val chatId: Long) : Config
    }
}

@Inject
internal class DefaultRootComponentFactory(
    private val homeFactory: HomeComponent.Factory,
    private val chatFactory: ChatComponent.Factory,
) : RootComponent.Factory {
    override fun invoke(componentContext: ComponentContext): RootComponent =
        DefaultRootComponent(componentContext, homeFactory, chatFactory)
}
