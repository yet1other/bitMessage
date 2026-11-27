package com.yet1other.bit.messaging.di

import com.yet1other.bit.common.state.MonotonicClock
import com.yet1other.bit.common.state.RandomBytes
import com.yet1other.bit.common.state.WallClock
import com.yet1other.bit.database.chat.ChatDao
import com.yet1other.bit.database.identity.IdentityDao
import com.yet1other.bit.database.message.MessageDao
import com.yet1other.bit.mesh.MeshRouterFactory
import com.yet1other.bit.messaging.MeshRuntime
import com.yet1other.bit.messaging.Messaging
import com.yet1other.bit.messaging.runtime.DefaultMessaging
import com.yet1other.bit.messaging.session.SessionLayerFactory
import com.yet1other.bit.transport.LinkManagerFactory
import com.yet1other.bit.vault.KeyVault
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn

/** The platform graphs provide [SessionLayerFactory]: raw mode in debug builds, nothing in release (ADR-027). */
@ContributesTo(AppScope::class)
@BindingContainer
object MessagingBindings {
    @SingleIn(AppScope::class)
    @Provides
    fun provideDefaultMessaging(
        vault: KeyVault,
        identities: IdentityDao,
        chats: ChatDao,
        messages: MessageDao,
        linkManagers: LinkManagerFactory,
        routers: MeshRouterFactory,
        sessions: SessionLayerFactory,
        clock: MonotonicClock,
        wall: WallClock,
        random: RandomBytes,
    ): DefaultMessaging = DefaultMessaging(vault, identities, chats, messages, linkManagers, routers, sessions, clock, wall, random)

    @Provides
    fun provideMessaging(messaging: DefaultMessaging): Messaging = messaging

    @Provides
    fun provideMeshRuntime(messaging: DefaultMessaging): MeshRuntime = messaging
}
