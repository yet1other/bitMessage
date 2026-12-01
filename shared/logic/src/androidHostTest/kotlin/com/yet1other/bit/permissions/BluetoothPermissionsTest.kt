package com.yet1other.bit.permissions

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BluetoothPermissionsTest {

    @Test
    fun android10And11NeedFineLocationLocationServicesAndBackgroundLocationForBackgroundScans() {
        for (sdk in 29..30) {
            val set = bluetoothPermissions(sdk)
            assertEquals(listOf("android.permission.ACCESS_FINE_LOCATION"), set.foreground, "API $sdk")
            assertEquals(listOf("android.permission.ACCESS_BACKGROUND_LOCATION"), set.background, "API $sdk")
            assertTrue(set.needsLocationServices, "API $sdk")
        }
    }

    @Test
    fun android12AndLaterNeedNearbyDevicesOnlyNoLocation() {
        for (sdk in 31..37) {
            val set = bluetoothPermissions(sdk)
            assertEquals(
                listOf(
                    "android.permission.BLUETOOTH_SCAN",
                    "android.permission.BLUETOOTH_CONNECT",
                    "android.permission.BLUETOOTH_ADVERTISE",
                ),
                set.foreground,
                "API $sdk",
            )
            assertTrue(set.background.isEmpty(), "API $sdk: neverForLocation covers background scans")
            assertFalse(set.needsLocationServices, "API $sdk")
            assertTrue(set.foreground.none { "LOCATION" in it }, "API $sdk")
        }
    }
}
