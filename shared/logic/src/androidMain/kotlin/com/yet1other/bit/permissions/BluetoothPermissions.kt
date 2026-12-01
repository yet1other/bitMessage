package com.yet1other.bit.permissions

import android.Manifest
import android.os.Build

/**
 * What BLE needs on each Android version (architecture §7.3).
 * - API 31+: the "Nearby devices" permissions. BLUETOOTH_SCAN is declared with `neverForLocation`, so neither
 *   location permission nor location services are needed, in the foreground or in the background.
 * - API 29-30: BLE scans need ACCESS_FINE_LOCATION **and** location services turned on; a scan in the background
 *   also needs ACCESS_BACKGROUND_LOCATION (asked on its own, after the foreground one; on API 30 only through the
 *   system settings). Background scanning is M8, so M2 asks for the foreground set only.
 */
data class BluetoothPermissionSet(
    val foreground: List<String>,
    /** Added for background scanning (M8). */
    val background: List<String>,
    val needsLocationServices: Boolean,
)

fun bluetoothPermissions(sdk: Int = Build.VERSION.SDK_INT): BluetoothPermissionSet =
    if (sdk >= Build.VERSION_CODES.S) {
        BluetoothPermissionSet(
            foreground = listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE),
            background = emptyList(),
            needsLocationServices = false,
        )
    } else {
        BluetoothPermissionSet(
            foreground = listOf(Manifest.permission.ACCESS_FINE_LOCATION),
            background = listOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION),
            needsLocationServices = true,
        )
    }
