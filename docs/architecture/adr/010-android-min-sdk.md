# ADR-010: Android minSdk 29

Status: **Decided** by the developer · 2026-11-27: minSdk 29

## Context
The template has `android-minSdk = "24"`. APIs this design needs:

| API | Level | Source |
|---|---|---|
| L2CAP CoC (`listenUsingInsecureL2capChannel`, `createInsecureL2capChannel`) | 29 | Android `BluetoothAdapter` / `BluetoothDevice` reference |
| Wi-Fi Aware data path with PSK (`WifiAwareNetworkSpecifier.Builder`, `setPskPassphrase`) | 29 (`setPmk` 30) | <https://developer.android.com/reference/android/net/wifi/aware/WifiAwareNetworkSpecifier.Builder> |
| `foregroundServiceType` in the manifest | 29 | Android FGS docs |
| LocalOnlyHotspot | 26 | Android `WifiManager` reference |

## Options
| Option | Pros | Cons |
|---|---|---|
| A. Keep 24 | more devices | two code paths for L2CAP and Wi-Fi Aware; BLE 5 features rare on old phones anyway |
| B. 29 (recommended) | one path for L2CAP, PSK data path, FGS types | drops Android 7-9 |
| C. 31 | one permission model (`BLUETOOTH_SCAN` etc.) | drops Android 10-11 devices still in use |

## Decision
B. Change `android-minSdk` to 29 in `gradle/libs.versions.toml` in M1.
