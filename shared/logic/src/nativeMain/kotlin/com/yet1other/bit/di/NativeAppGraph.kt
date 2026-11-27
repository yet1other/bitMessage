package com.yet1other.bit.di

import com.yet1other.bit.database.driver.DatabaseDriverFactory
import com.yet1other.bit.database.driver.nativeDatabaseDriverFactory
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.createGraph

/** The graph of the Apple apps (iOS now, macOS when its target is added). */
@DependencyGraph(AppScope::class)
internal interface NativeAppGraph : AppGraph {

    @Provides
    fun databaseDriverFactory(): DatabaseDriverFactory = nativeDatabaseDriverFactory()
}

fun createNativeAppGraph(): AppGraph = createGraph<NativeAppGraph>()
