# 9. Error handling and observability

## 9.1 Error model

- Expected failures are values: each boundary returns a sealed result (`SendResult`, `SessionResult`,
  `KeyVaultResult`, `DriverResult`, `MediaResult`, …). Exceptions are only for programmer errors.
- Platform exceptions (Blue Falcon, CoreBluetooth, `BluetoothGatt`, SQLite, Keychain) are caught at the
  adapter and mapped once to a domain error with a **class**:

| Class | Meaning | Reaction |
|---|---|---|
| `Transient` | timeout, link lost, ATT error, GATT 133, busy | retry with backoff, no UI |
| `Unavailable` | Bluetooth off, permission missing, protected data unavailable | change runtime mode; UI state ("Bluetooth is off") |
| `Peer` | malformed packet, bad signature, handshake failure | drop + counter; repeated → peer link backoff |
| `Permanent` | Outbox expired, transfer hash mismatch twice, wipe step failed | UI state (Failed, Retry, "Wipe did not finish") |
| `Bug` | state machine got an impossible input | counter `sm_unexpected_event`, ignore, never crash in release |

- No error path deletes user data. "Key not available" never becomes "no identity" (§3.8, ADR-005).

## 9.2 Logs

One entry point: `Log.event(name, level, fields)` in `:core:common` on top of Kermit (template `Log`).

| Allowed in a log field | Never in a log |
|---|---|
| event name, state names, durations, sizes, counts, error class and code, link role, bearer, MTU, hop count, battery profile | keys, nonces, plaintext, ciphertext, QR content, check codes, safety numbers, fingerprints, `PeerId`, nicknames, status texts, file names, BLE addresses, device identifiers, message IDs |
| `peerRef`: first 4 hex of HMAC(process-random salt, PeerId) — stable within one process run, unlinkable across runs | |

- Field names are an allow-list per event (compile-time `LogField` enum). A log call with a free-form string
  for user content does not compile in `:core:*` (lint rule, M1).
- Release builds: Info and above to the platform log; no file logs. Debug builds: Debug and a 1 000-entry
  in-memory ring buffer for the diagnostics screen.

## 9.3 Counters

In memory (`MeshMetrics`, a `StateFlow<Map<Counter, Long>>`), reset per process. Shown on a debug-only
diagnostics screen and in the debug "copy diagnostics" text. Not sent anywhere: there is no server.

| Area | Counters |
|---|---|
| Links | `link_connect_attempts`, `link_connect_failures{reason}`, `link_drops{reason}`, `duplicate_links_closed`, `att_timeouts`, `gatt_133`, `l2cap_open_failures`, `backoff_entries` |
| Mesh | `packets_in{type}`, `packets_out{type}`, `relayed{type}`, `dedup_drops`, `ttl_drops`, `clock_skew_drops`, `bad_signature_drops`, `version_drops`, `fragment_timeouts`, `queue_drops{class}`, `relay_file_drops` |
| Sessions | `handshakes_started`, `handshakes_ok`, `handshake_failures{reason}`, `decrypt_failures`, `replay_drops` |
| Delivery | `outbox_enqueued`, `outbox_retries`, `outbox_expired`, `acks_sent`, `acks_received`, `duplicate_messages_received` |
| Files | `chunks_sent`, `chunk_retries`, `transfers_paused`, `transfers_resumed`, `hash_mismatches` |
| Runtime | `locked_launches`, `inbox_drops{owner}`, `sm_unexpected_event{machine}`, `wipe_failures{step}` |
| Battery | time in each power profile, scan starts, advertise starts |

Each milestone's exit criteria name the counters that must stay at zero in the simulated mesh
(for example `sm_unexpected_event`, `duplicate_messages_shown`).
