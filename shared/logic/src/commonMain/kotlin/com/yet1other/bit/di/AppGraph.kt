package com.yet1other.bit.di

import com.yet1other.bit.feature.root.RootComponent

/**
 * What the platform apps take from the graph. The `@DependencyGraph` itself lives in each platform
 * source set ([AndroidAppGraph], `NativeAppGraph` in nativeMain) so it can provide platform-only bindings.
 */
interface AppGraph {
    val rootComponentFactory: RootComponent.Factory
}
