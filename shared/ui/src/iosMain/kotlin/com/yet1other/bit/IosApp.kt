package com.yet1other.bit

import androidx.compose.ui.window.ComposeUIViewController
import com.arkivanov.essenty.lifecycle.ApplicationLifecycle
import com.yet1other.bit.transport.ble.appleBleRadio
import com.yet1other.bit.ui.App
import platform.Foundation.NSCoder
import platform.UIKit.UIViewController

/**
 * The iOS entry point, owned by the Swift `AppDelegate` (`IosApp()`). Only the UIKit parts live here
 * (ApplicationLifecycle, ComposeUIViewController); the graph, root and state live in `AppRoot` (nativeMain).
 */
class IosApp {
    private val appRoot = AppRoot(ApplicationLifecycle(), appleBleRadio(), IosBluetoothAccess())

    /** `application(_:didFinishLaunchingWithOptions:)` */
    fun start() = appRoot.start()

    /** `.onOpenURL` (debug links of debug builds; ignored otherwise). */
    fun openUrl(url: String) = appRoot.openUrl(url)

    /** `application(_:shouldSaveSecureApplicationState:)` */
    fun saveState(coder: NSCoder) = appRoot.saveState(coder)

    /** `application(_:shouldRestoreSecureApplicationState:)`, called before the UI exists. */
    fun restoreState(coder: NSCoder) = appRoot.restoreState(coder)

    fun mainViewController(): UIViewController = ComposeUIViewController { App(appRoot.component) }
}
