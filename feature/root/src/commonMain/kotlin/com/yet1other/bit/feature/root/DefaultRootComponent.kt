package com.yet1other.bit.feature.root

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.router.stack.StackNavigation
import com.arkivanov.decompose.router.stack.childStack
import com.arkivanov.decompose.router.stack.pop
import com.arkivanov.decompose.router.stack.replaceAll
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.common.decompose.coroutineScope
import com.yet1other.bit.domain.identity.IdentityRepository
import com.yet1other.bit.domain.identity.IdentityState
import com.yet1other.bit.domain.settings.SettingsRepository
import com.yet1other.bit.domain.settings.ThemeMode
import com.yet1other.bit.feature.onboarding.OnboardingComponent
import com.yet1other.bit.feature.tab.main.tab.TabComponent
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

internal class DefaultRootComponent(
    componentContext: ComponentContext,
    private val factories: RootFactories,
    identity: IdentityRepository,
    settings: SettingsRepository,
) : RootComponent, ComponentContext by componentContext {

    private val navigation = StackNavigation<Config>()
    private val mutableTheme = MutableValue(ThemeMode.System)

    override val stack: Value<ChildStack<*, RootComponent.Child>> = childStack(
        source = navigation,
        serializer = Config.serializer(),
        initialConfiguration = Config.Waiting(blocked = false),
        childFactory = ::child,
    )

    override val theme: Value<ThemeMode> = mutableTheme

    override fun onBackClicked() = navigation.pop()

    init {
        val scope = coroutineScope()
        scope.launch { identity.state.collect(::onIdentity) }
        scope.launch { settings.theme.collect { mutableTheme.value = it } }
    }

    /** Onboarding until Ready; restored tabs stay as they are. The stack always holds one destination. */
    private fun onIdentity(state: IdentityState) {
        val top = stack.value.active.configuration
        when (state) {
            IdentityState.Loading -> Unit
            IdentityState.NeedsOnboarding -> if (top != Config.Onboarding) navigation.replaceAll(Config.Onboarding)
            is IdentityState.Ready -> if (top != Config.Tab) navigation.replaceAll(Config.Tab)
            IdentityState.Locked, IdentityState.Failed -> navigation.replaceAll(Config.Waiting(blocked = true))
        }
    }

    private fun child(config: Config, context: ComponentContext): RootComponent.Child =
        when (config) {
            is Config.Waiting -> RootComponent.Child.Waiting(config.blocked)
            Config.Onboarding -> RootComponent.Child.Onboarding(factories.onboarding(context))
            Config.Tab -> RootComponent.Child.Tab(factories.tab(context))
        }

    @Serializable
    private sealed interface Config {
        @Serializable
        data class Waiting(val blocked: Boolean) : Config

        @Serializable
        data object Onboarding : Config

        @Serializable
        data object Tab : Config
    }
}

/** The children's factories (Metro wires each). */
@Inject
internal class RootFactories(
    val onboarding: OnboardingComponent.Factory,
    val tab: TabComponent.Factory,
)

@Inject
internal class DefaultRootComponentFactory(
    private val factories: RootFactories,
    private val identity: IdentityRepository,
    private val settings: SettingsRepository,
) : RootComponent.Factory {
    override fun invoke(componentContext: ComponentContext): RootComponent =
        DefaultRootComponent(componentContext, factories, identity, settings)
}
