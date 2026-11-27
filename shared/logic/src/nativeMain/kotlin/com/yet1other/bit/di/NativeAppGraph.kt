package com.yet1other.bit.di

import com.yet1other.bit.database.driver.DatabaseDriverFactory
import com.yet1other.bit.database.driver.nativeDatabaseDriverFactory
import com.yet1other.bit.messaging.session.SessionLayerFactory
import com.yet1other.bit.transport.radio.BleRadio
import com.yet1other.bit.vault.SecretStore
import com.yet1other.bit.vault.nativeSecretStore
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.createGraphFactory

/** The graph of the Apple apps (iOS now, macOS when its target is added). */
@DependencyGraph(AppScope::class)
internal interface NativeAppGraph : AppGraph {

    @Provides
    fun databaseDriverFactory(): DatabaseDriverFactory = nativeDatabaseDriverFactory()

    @SingleIn(AppScope::class)
    @Provides
    fun secretStore(): SecretStore = nativeSecretStore()

    @DependencyGraph.Factory
    fun interface Factory {
        fun create(@Provides radio: BleRadio, @Provides sessions: SessionLayerFactory): NativeAppGraph
    }
}

/** [radio] is the platform radio (`appleBleRadio()` on iOS); [sessions] comes from the build (ADR-027). */
fun createNativeAppGraph(radio: BleRadio, sessions: SessionLayerFactory): AppGraph =
    createGraphFactory<NativeAppGraph.Factory>().create(radio, sessions)
