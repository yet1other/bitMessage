package com.yet1other.bit.di

import android.content.Context
import com.yet1other.bit.database.driver.DatabaseDriverFactory
import com.yet1other.bit.database.driver.androidDatabaseDriverFactory
import com.yet1other.bit.messaging.session.SessionLayerFactory
import com.yet1other.bit.transport.ble.androidBleRadio
import com.yet1other.bit.transport.radio.BleRadio
import com.yet1other.bit.vault.SecretStore
import com.yet1other.bit.vault.androidSecretStore
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.createGraphFactory

@DependencyGraph(AppScope::class)
internal interface AndroidAppGraph : AppGraph {

    @Provides
    fun databaseDriverFactory(context: Context): DatabaseDriverFactory = androidDatabaseDriverFactory(context)

    @SingleIn(AppScope::class)
    @Provides
    fun bleRadio(context: Context): BleRadio = androidBleRadio(context)

    @SingleIn(AppScope::class)
    @Provides
    fun secretStore(context: Context): SecretStore = androidSecretStore(context)

    @DependencyGraph.Factory
    fun interface Factory {
        fun create(@Provides context: Context, @Provides sessions: SessionLayerFactory): AndroidAppGraph
    }
}

/** [sessions] comes from the build type: raw mode in debug, [SessionLayerFactory.Unavailable] in release (ADR-027). */
fun createAndroidAppGraph(context: Context, sessions: SessionLayerFactory): AppGraph =
    createGraphFactory<AndroidAppGraph.Factory>().create(context.applicationContext, sessions)
