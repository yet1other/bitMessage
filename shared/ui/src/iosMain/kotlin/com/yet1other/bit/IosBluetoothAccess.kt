package com.yet1other.bit

import com.yet1other.bit.domain.device.BluetoothAccess
import com.yet1other.bit.domain.device.BluetoothPermission
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import platform.CoreBluetooth.CBCentralManager
import platform.CoreBluetooth.CBCentralManagerDelegateProtocol
import platform.CoreBluetooth.CBManager
import platform.CoreBluetooth.CBManagerAuthorizationAllowedAlways
import platform.CoreBluetooth.CBManagerAuthorizationNotDetermined
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.darwin.NSObject

/**
 * The Bluetooth permission on iOS: `CBManager.authorization`. Asking = creating a central manager, which makes
 * iOS show its prompt; the answer arrives with the manager's next state update. Re-read when the app becomes
 * active (back from Settings). Used on the main thread only.
 */
class IosBluetoothAccess : BluetoothAccess {
    private val state = MutableStateFlow(read())
    private var pending: CompletableDeferred<BluetoothPermission>? = null
    private var prompter: CBCentralManager? = null

    private val delegate = object : NSObject(), CBCentralManagerDelegateProtocol {
        override fun centralManagerDidUpdateState(central: CBCentralManager) {
            state.value = read()
            if (state.value != BluetoothPermission.NotAsked) {
                pending?.complete(state.value)
                pending = null
                prompter = null
            }
        }
    }

    override val permission: StateFlow<BluetoothPermission> = state.asStateFlow()

    init {
        NSNotificationCenter.defaultCenter.addObserverForName(
            UIApplicationDidBecomeActiveNotification, null, NSOperationQueue.mainQueue,
        ) { _ -> state.value = read() }
    }

    override suspend fun request(): BluetoothPermission {
        if (state.value != BluetoothPermission.NotAsked) return state.value
        val result = pending ?: CompletableDeferred<BluetoothPermission>().also { pending = it }
        if (prompter == null) prompter = CBCentralManager(delegate = delegate, queue = null)
        return result.await()
    }

    override fun openSettings() {
        val url = NSURL.URLWithString(UIApplicationOpenSettingsURLString) ?: return
        UIApplication.sharedApplication.openURL(url, emptyMap<Any?, Any?>(), null)
    }

    private fun read(): BluetoothPermission = when (CBManager.authorization) {
        CBManagerAuthorizationAllowedAlways -> BluetoothPermission.Granted
        CBManagerAuthorizationNotDetermined -> BluetoothPermission.NotAsked
        else -> BluetoothPermission.Denied
    }
}
