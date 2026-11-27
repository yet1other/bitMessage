# ADR-015: Fast transfer: Wi-Fi Aware and local hotspot

Status: Accepted (fixed decision); iOS facts **not verified** · 2026-11-27

## Context
Fixed: Wi-Fi Aware Android-Android and iPhone-iPhone; local hotspot for large files between Android and iPhone
(Android LocalOnlyHotspot + iOS `NEHotspotConfiguration`); own expect/actual, iOS through a Swift bridge;
capabilities only inside Noise; the Wi-Fi Aware PSK is derived from the Noise handshake; Android-iPhone Wi-Fi
Aware behind a flag.

## Facts
| Fact | Status / source |
|---|---|
| Android Wi-Fi Aware from API 26; secure data path `setPskPassphrase` API 29, `setPmk` API 30; Aware pairing (`setPairingConfig`) API 34 | <https://developer.android.com/reference/android/net/wifi/aware/WifiAwareNetworkSpecifier.Builder>, `PublishConfig.Builder` |
| iOS Wi-Fi Aware pairing UI, whether an app can set its own PSK, supported devices, entitlement | **not verified** (Apple pages did not render for us) |
| Wi-Fi Aware Android ↔ iPhone | **not verified** / not proven (task input) |

## Decision
- Secret: `fastSecret = HKDF(handshakeHash, info = "bitmessage/fast/1" ‖ fileId)`. Android: PMK = 32 bytes of
  `fastSecret` via `setPmk`. Hotspot: SSID suffix and WPA2 passphrase from `fastSecret`, sent inside Noise.
- iOS Wi-Fi Aware: if the system pairing owns the link keys, the app cannot set the PSK; then the PSK rule
  does not apply on iOS. **Whatever the bearer, every chunk is AEAD-encrypted with the per-file key**
  (FILE_CHUNK), so link-layer keys are defence in depth only.
- Capability flags (`wifiAware`, `wifiAwareNeedsPairing`, `hotspotClient`, `hotspotHost`) only in PEER_STATE.
  "Pair for fast transfer" shows when the peer says `wifiAwareNeedsPairing` (design note: the app does not
  know the peer platform).
- Fast transfer only while the app is in the foreground; Paused otherwise.

## Open
The developer runs the iOS Wi-Fi Aware test (pairing flow, PSK control, entitlement) before M10. Until then the
iOS facts stay "not verified", fast transfer stays behind its flag, and C13 stays on hold (design).
