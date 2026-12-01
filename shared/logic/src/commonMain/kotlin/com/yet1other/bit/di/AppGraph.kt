package com.yet1other.bit.di

import com.yet1other.bit.domain.identity.IdentityRepository
import com.yet1other.bit.feature.root.RootComponent
import com.yet1other.bit.messaging.Messaging
import com.yet1other.bit.messaging.runtime.DefaultMessaging

/**
 * What the platform apps take from the graph. The `@DependencyGraph` itself lives in each platform
 * source set ([AndroidAppGraph], `NativeAppGraph` in nativeMain) so it can provide platform-only bindings.
 */
interface AppGraph {
    val rootComponentFactory: RootComponent.Factory

    /**
     * Read at launch: it starts the mesh once an identity exists and Bluetooth is allowed (no app starts the
     * runtime itself any more).
     */
    val identityRepository: IdentityRepository

    /** For the debug tools of debug builds. */
    val messaging: Messaging

    /** The counters as one line, no identifiers (debug tools). */
    fun diagnostics(): String {
        val runtime = messaging as? DefaultMessaging
        val state = identityRepository.state.value::class.simpleName
        return "mode=${runtime?.mode?.value} identity=$state ${runtime?.diagnostics()}"
    }

    /** Debug tools: a timeline mark, and the device-test link drop. */
    fun debugMark() {
        (messaging as? DefaultMessaging)?.debugMark()
    }

    fun debugDropLinks() {
        (messaging as? DefaultMessaging)?.debugDropLinks()
    }
}
