package com.yet1other.bit.common.di

import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.yet1other.bit.common.AppDispatchers
import com.yet1other.bit.common.state.MonotonicClock
import com.yet1other.bit.common.state.RandomBytes
import com.yet1other.bit.common.state.SystemClocks
import com.yet1other.bit.common.state.WallClock
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import kotlin.random.Random

@ContributesTo(AppScope::class)
@BindingContainer
object CommonBindings {
    @SingleIn(AppScope::class)
    @Provides
    fun provideStoreFactory(): StoreFactory = DefaultStoreFactory()

    @SingleIn(AppScope::class)
    @Provides
    fun provideAppDispatchers(): AppDispatchers = AppDispatchers()

    @Provides
    fun provideMonotonicClock(): MonotonicClock = SystemClocks.monotonic

    @Provides
    fun provideWallClock(): WallClock = SystemClocks.wall

    /**
     * M1: message ids, packet ids, link nonces and the raw-mode PeerId (ADR-027). Not a CSPRNG; M2 replaces it
     * with the platform secure random from cryptography-kotlin before any key is made.
     */
    @Provides
    fun provideRandomBytes(): RandomBytes = RandomBytes { size -> Random.Default.nextBytes(size) }
}
