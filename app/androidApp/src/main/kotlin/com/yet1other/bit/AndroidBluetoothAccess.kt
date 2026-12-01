package com.yet1other.bit

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import com.yet1other.bit.domain.device.BluetoothAccess
import com.yet1other.bit.domain.device.BluetoothPermission
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The Bluetooth permissions of architecture §7.3: "Nearby devices" (scan, connect, advertise) on Android 12+,
 * fine location on Android 10 and 11 (BLE scans need it there). Asking needs an Activity: [attach] registers
 * the launcher in `onCreate`; [refresh] re-reads the state when the app comes back from the settings.
 */
class AndroidBluetoothAccess(private val context: Context) : BluetoothAccess {
    private val prefs = context.getSharedPreferences("bluetooth_access", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())
    private var launcher: ActivityResultLauncher<Array<String>>? = null
    private var pending: CompletableDeferred<BluetoothPermission>? = null

    override val permission: StateFlow<BluetoothPermission> = state.asStateFlow()

    fun attach(activity: ComponentActivity) {
        launcher = activity.registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            prefs.edit().putBoolean(ASKED, true).apply()
            refresh()
            pending?.complete(state.value)
            pending = null
        }
    }

    fun refresh() {
        state.value = read()
    }

    override suspend fun request(): BluetoothPermission {
        if (state.value == BluetoothPermission.Granted) return BluetoothPermission.Granted
        val launch = launcher ?: return state.value
        val result = CompletableDeferred<BluetoothPermission>().also { pending = it }
        launch.launch(PERMISSIONS.toTypedArray())
        return result.await()
    }

    override fun openSettings() {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    private fun read(): BluetoothPermission = when {
        PERMISSIONS.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED } -> BluetoothPermission.Granted
        prefs.getBoolean(ASKED, false) -> BluetoothPermission.Denied
        else -> BluetoothPermission.NotAsked
    }

    private companion object {
        const val ASKED = "asked"
        val PERMISSIONS = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE)
        } else {
            listOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }
}
