package com.yet1other.bit.feature.tab.chats.di

import com.yet1other.bit.feature.tab.chats.ChatsComponent
import com.yet1other.bit.feature.tab.chats.ChatsComponentFactory
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.Binds
import dev.zacsweers.metro.ContributesTo

@ContributesTo(AppScope::class)
@BindingContainer
abstract class ChatsBindings {
    @Binds
    internal abstract val ChatsComponentFactory.bindChatsComponentFactory: ChatsComponent.Factory
}
