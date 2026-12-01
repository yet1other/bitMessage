package com.yet1other.bit.data.di

import com.yet1other.bit.data.chat.DefaultChatRepository
import com.yet1other.bit.data.identity.DefaultIdentityRepository
import com.yet1other.bit.data.settings.DefaultSettingsRepository
import com.yet1other.bit.domain.chat.ChatRepository
import com.yet1other.bit.domain.identity.IdentityRepository
import com.yet1other.bit.domain.settings.SettingsRepository
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.Binds
import dev.zacsweers.metro.ContributesTo

@ContributesTo(AppScope::class)
@BindingContainer
abstract class DataBindings {
    @Binds
    internal abstract val DefaultChatRepository.bindChatRepository: ChatRepository

    @Binds
    internal abstract val DefaultIdentityRepository.bindIdentityRepository: IdentityRepository

    @Binds
    internal abstract val DefaultSettingsRepository.bindSettingsRepository: SettingsRepository
}
