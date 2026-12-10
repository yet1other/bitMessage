<!-- Draft for https://github.com/Reedyuk/blue-falcon/issues (and the PR below). Not posted. BLE review 2026-12-09, finding 1. -->

> **Answered upstream (2026-12-10):** Blue Falcon 3.8.2 adds this as `ScanConfig.platformServiceFilter` (#349), off by default. BitMessage is on 3.8.2 and leaves it off, so its scan is as in 3.8.1; turning it on is a separate decision with its own device runs. Do not post this draft.

# [android] Let a scan use a platform `ScanFilter` on the service UUID (opt-in)

## Summary

`AndroidEngine.scan(filters, config)` always passes one empty `ScanFilter.Builder().build()` to
`BluetoothLeScanner.startScan` and matches `ServiceFilter`s in software (`matchesActiveFilters`). That was done on
purpose for #222: some accessories (Xiaomi, `0000fe95-...`) put their UUID only in the service data AD structure,
which a platform `setServiceUuid` filter does not match.

For an app that needs to scan with the screen off, an unfiltered scan is the wrong default. Android treats it as
unfiltered whatever the software matching does:

- Since Android 8.1 an unfiltered scan stops while the screen is off (AOSP "Stop unfiltered BLE scanning on screen
  off"). An empty `ScanFilter` counts as unfiltered on many builds.
- After 30 min an unfiltered scan is downgraded to `SCAN_MODE_OPPORTUNISTIC`: it sees nothing unless another app
  scans. BitMessage sees this on a Pixel 6a with Android 17 (`docs/architecture/14-device-results.md`, run
  2026-12-01: no reconnect for 400 s) and works around it by restarting the scan every 25 min (`ScanLoop`).
- Every advertisement around wakes the app processor, where a hardware filter would drop it in the controller.

There is no way around this from outside the engine: `ScanConfig` has `mode`, `reportDelay` and `allowDuplicates`
only, and the `ScanFilter` list is built inside `scan`.

## Versions

Blue Falcon 3.8.1 (latest on Maven Central on 2026-12-09), `blue-falcon-engine-android`, `AndroidEngine.kt`
`scan(filters, config)`, about lines 190-217.

## Proposed API

One opt-in field on `ScanConfig`, so the #222 default stays as it is:

```kotlin
data class ScanConfig(
    val mode: ScanMode = ScanMode.LowLatency,
    val reportDelay: Duration = Duration.ZERO,
    val allowDuplicates: Boolean = true,
    /**
     * Android only. When true and [filters] is not empty, the scan passes one platform `ScanFilter` per
     * [ServiceFilter] (`setServiceUuid`), so Android filters in the controller and keeps the scan running with the
     * screen off. Devices that put their UUID only in service data are then not found (#222). Default false.
     * Ignored on iOS / macOS, which always filter by service in Core Bluetooth.
     */
    val platformServiceFilter: Boolean = false,
)
```

The table in `ScanConfig`'s KDoc gets one row: `platformServiceFilter` | `ScanFilter.Builder().setServiceUuid` |
Ignored | Ignored.

## Proposed change in `AndroidEngine.scan`

```diff
-            val scanFilters: List<ScanFilter> = listOf(ScanFilter.Builder().build())
+            val scanFilters: List<ScanFilter> =
+                if (config.platformServiceFilter && filters.isNotEmpty()) {
+                    filters.map { ScanFilter.Builder().setServiceUuid(ParcelUuid.fromString(it.uuid.toString())).build() }
+                } else {
+                    listOf(ScanFilter.Builder().build())
+                }
```

`matchesActiveFilters` stays: with a platform filter it only confirms what the controller already matched. Nothing
else changes; `BlueFalcon.scan` already passes a non-default `ScanConfig` to the engine.

A unit test can check the `ScanFilter` list handed to a fake `BluetoothLeScanner`: one filter per `ServiceFilter`
with the flag, one empty filter without it (the #222 test stays as it is).

## What BitMessage does with it

After a release with the field, one line in `BlueFalconRadio` (`core/transport/src/bleMain`):

```kotlin
engine.scan(listOf(ServiceFilter(GattProfile.SERVICE)), ScanConfig(allowDuplicates = true, platformServiceFilter = true))
```

This is safe for us: our Android advertisement puts the service UUID in the advertising packet's service UUID list
(`AdvertiseConfig.serviceUuids` → `toAndroidAdvertisementPacket`), not in service data, and the iPhone in the
foreground does the same (`CBAdvertisementDataServiceUUIDsKey`). An iPhone in the background moves the UUID to the
overflow area; neither the software match nor a platform filter sees it (review finding 8, separate).

Keep `ScanLoop`'s 25 min restart until the device matrix shows the filtered scan is not downgraded after 30 min
(screen off, over 30 min, Pixel 6a). The version bump in `gradle/libs.versions.toml` is the lead's change.

## Prior art

bitchat-android builds a hardware filter on its service UUID (`BluetoothGattClientManager.kt`, around line 212).

## Alternative if the field is not wanted upstream

BitMessage could run its own `BluetoothLeScanner` scan with a service UUID filter in `androidMain` and connect with
`engine.retrievePeripheral(address)` (3.8.1 `connect` registers a peripheral it never scanned). That is a second
scanner beside Blue Falcon's and is not proposed here.
