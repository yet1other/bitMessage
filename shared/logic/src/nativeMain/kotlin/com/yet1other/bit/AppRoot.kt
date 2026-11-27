package com.yet1other.bit

import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.Lifecycle
import com.arkivanov.essenty.statekeeper.StateKeeperDispatcher
import com.yet1other.bit.di.AppGraph
import com.yet1other.bit.di.createNativeAppGraph
import com.yet1other.bit.feature.root.RootComponent
import com.yet1other.bit.transport.radio.BleRadio
import platform.Foundation.NSCoder

/**
 * The graph, the root component and its saved state for an Apple app. The platform entry point passes the
 * app's [lifecycle] (iOS: `ApplicationLifecycle()`) and its [radio], calls [start] at launch, forwards the
 * system's state restoration to [saveState] / [restoreState] and reads [component] once the UI is created.
 */
class AppRoot(private val lifecycle: Lifecycle, radio: BleRadio) {

    private val graph: AppGraph = createNativeAppGraph(radio, BuildMode.sessions)
    private val debugLinks = BuildMode.debugLinks(graph)
    private var stateKeeper = StateKeeperDispatcher(savedState = null)

    val component: RootComponent by lazy {
        graph.rootComponentFactory(DefaultComponentContext(lifecycle = lifecycle, stateKeeper = stateKeeper))
    }

    /** Opens the vault and starts the Bluetooth stack (M1: foreground only). */
    fun start() = graph.meshRuntime.start()

    /** Debug builds: `bitmessage://debug/...` links of the device tests. Others: ignored. */
    fun openUrl(url: String) = debugLinks(url)

    fun saveState(coder: NSCoder) = save(coder, stateKeeper.save())

    fun restoreState(coder: NSCoder) {
        stateKeeper = StateKeeperDispatcher(savedState = restore(coder))
    }
}
