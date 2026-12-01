package com.yet1other.bit.feature.root

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.backhandler.BackHandlerOwner
import com.yet1other.bit.domain.settings.ThemeMode
import com.yet1other.bit.feature.chat.ChatComponent
import com.yet1other.bit.feature.home.HomeComponent
import com.yet1other.bit.feature.onboarding.OnboardingComponent
import com.yet1other.bit.feature.settings.SettingsComponent

/**
 * The app's root: a stack of full-screen destinations. It follows the identity: onboarding (C1) until the
 * identity is Ready, then the Chats and Settings tabs (People and Outbox come with M3 and M4) and the chats.
 * [backHandler] drives predictive back on Android and the swipe back on iOS.
 */
interface RootComponent : BackHandlerOwner {
    val stack: Value<ChildStack<*, Child>>

    /** C10 Appearance. */
    val theme: Value<ThemeMode>

    /** Pops the top destination (the platform back gesture is handled by the stack itself). */
    fun onBack()

    fun onTabSelected(tab: Tab)

    enum class Tab { Chats, Settings }

    sealed class Child {
        /** Before the identity is known; [blocked] when the keys cannot be read (locked phone) or failed. */
        data class Waiting(val blocked: Boolean) : Child()
        class Onboarding(val component: OnboardingComponent) : Child()
        class Home(val component: HomeComponent) : Child()
        class Settings(val component: SettingsComponent) : Child()
        class Chat(val component: ChatComponent) : Child()
    }

    fun interface Factory {
        operator fun invoke(componentContext: ComponentContext): RootComponent
    }
}
