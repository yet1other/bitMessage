package com.yet1other.bit.di

import com.yet1other.bit.feature.root.RootComponent
import com.yet1other.bit.messaging.MeshRuntime
import com.yet1other.bit.messaging.Messaging
import com.yet1other.bit.messaging.runtime.DefaultMessaging

/**
 * What the platform apps take from the graph. The `@DependencyGraph` itself lives in each platform
 * source set ([AndroidAppGraph], `NativeAppGraph` in nativeMain) so it can provide platform-only bindings.
 */
interface AppGraph {
    val rootComponentFactory: RootComponent.Factory

    /** Started once by the app (Android: after the Bluetooth permissions; iOS: at launch). */
    val meshRuntime: MeshRuntime

    /** For the debug tools of raw-mode builds. */
    val messaging: Messaging

    /** The M1 counters as one line, no identifiers (debug tools). */
    fun diagnostics(): String = (messaging as? DefaultMessaging)?.diagnostics()?.toString().orEmpty()
}
