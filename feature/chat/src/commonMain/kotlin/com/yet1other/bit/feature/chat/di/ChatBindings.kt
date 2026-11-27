package com.yet1other.bit.feature.chat.di

import com.yet1other.bit.feature.chat.ChatComponent
import com.yet1other.bit.feature.chat.DefaultChatComponentFactory
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.Binds
import dev.zacsweers.metro.ContributesTo

@ContributesTo(AppScope::class)
@BindingContainer
abstract class ChatBindings {
    @Binds
    internal abstract val DefaultChatComponentFactory.bindChatComponentFactory: ChatComponent.Factory
}
