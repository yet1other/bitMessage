package com.yet1other.bit

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.location.LocationManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import com.yet1other.bit.domain.device.BluetoothAccess
import com.yet1other.bit.domain.device.BluetoothPermission
import com.yet1other.bit.permissions.bluetoothPermissions
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The Bluetooth permissions of architecture §7.3, per Android version from [bluetoothPermissions]: "Nearby
 * devices" on Android 12+, fine location plus location services on Android 10 and 11. Asking needs an Activity:
 * [attach] registers the launcher in `onCreate`; [refresh] re-reads the state when the app comes back from the
 * settings.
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
        launch.launch(PERMISSIONS.foreground.toTypedArray())
        return result.await()
    }

    override fun openLocationSettings() {
        context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    override fun openSettings() {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    private fun read(): BluetoothPermission = when {
        PERMISSIONS.foreground.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED } ->
            if (PERMISSIONS.needsLocationServices && !locationOn()) BluetoothPermission.LocationOff else BluetoothPermission.Granted
        prefs.getBoolean(ASKED, false) -> BluetoothPermission.Denied
        else -> BluetoothPermission.NotAsked
    }

    private fun locationOn(): Boolean =
        (context.getSystemService(Context.LOCATION_SERVICE) as LocationManager).isLocationEnabled

    private companion object {
        const val ASKED = "asked"
        val PERMISSIONS = bluetoothPermissions()
    }
}
