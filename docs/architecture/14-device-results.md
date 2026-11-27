# 14. Device results

Measured numbers from real phones, one section per run. Each section names the date, the devices and the
build. The scripts are `scripts/device-test/dt.sh` (drives both phones) and `scripts/device-test/report.py`
(counts from the two pulled databases).

## M1: 2026-11-27

| | |
|---|---|
| Android | Pixel 6a, Android 17 (SDK 37, build CP4A.261105.040.A1) |
| iOS | iPhone 16 Pro, iOS 27.2.1 (24B156) |
| Pairing | none (the phones were never bonded) |
| Placement | same room, both apps in the foreground; distance not recorded |
| Build | debug, raw mode (ADR-027), Blue Falcon 3.8.0; commits up to "Transport: look up GATT characteristics at use" |
| Burst | `bitmessage://debug/burst`: N texts "<tag> i/N", each committed like a typed one; interval 0 or 100 ms |

**Counted as:** *delivered* = sender rows with status `DELIVERED`; *duplicated* = receiver texts stored more
than once; *lost* = texts with no receiver row. Burst time and latency (commit → `DELIVERY_ACK`) use the
sender's clock only. Receive times are on the receiver's clock, which differed from the Mac's by up to about
1 s. Events (kill, Bluetooth) are timed on the Mac when the command returned. All times are from the start
of the burst command (t0).

### Burst, both directions

| Run | Direction | Sent | Delivered | Duplicated | Lost | All acked in | Latency p50 / p95 / max |
|---|---|---|---|---|---|---|---|
| A1 | Android → iPhone | 100 | 100 | 0 | 0 | 2.1 s | 1001 / 1585 / 1831 ms |
| I1 | iPhone → Android | 100 | 100 | 0 | 0 | 2.0 s | 1073 / 1606 / 1851 ms |
| K1 | Android → iPhone | 100 | 100 | 0 | 0 | 2.3 s | 1175 / 1799 / 2064 ms |

K1 was meant as a kill test, but the kill landed 16 s after the burst started, after all 100 were acked, so
it counts as a third plain burst. A burst sustains about 45-50 messages/s.

### Receiving app killed during a send (interval 100 ms)

| Run | Direction | Kill / relaunch | Stored before the kill | Stored after relaunch | First after relaunch | Last stored | Delivered / duplicated / lost |
|---|---|---|---|---|---|---|---|
| K2 | Android → iPhone (iPhone killed) | +7.3 s / +15.8 s | 61 | 39 | 21.5 s | +38.8 s | 100 / 0 / 0 |
| K3 | iPhone → Android (Android killed) | +20.6 s / +26.1 s | 25 | 67 | 4.5 s | +53.0 s | 100 / 0 / 0 |

- After relaunch the receiver's counters show `duplicateMessagesReceived = 0` (K2: 39 received; K3: 67
  received). Every message arrived once.
- K3: the iOS deep-link launch took 17 s, so the send started at about +17 s and the kill came about 3.5 s
  into it. 25 + 67 = 92: 8 rows carry receive times inside the kill window because of the clock offset above.
- The tail is the ack timeout. A message written to the link just before the kill stays `Sent` until the
  30 s ack timeout (`Sent → Queued`, 04-state-machines.md) and is then sent again.

### Bluetooth off and on during a send (Android radio, interval 100 ms)

| Run | Direction | Bluetooth off / on | Before off | First after on | Last | Delivered / duplicated / lost |
|---|---|---|---|---|---|---|
| B1 | Android → iPhone | +3.5 s / +13.8 s | 19 acked | ack 16.2 s after on | ack +47.5 s | 100 / 0 / 0 |
| B2 | iPhone → Android | +16.8 s / +27.2 s | 27 received | received 3.2 s after on | received +48.0 s | 100 / 0 / 0 |

The link came back by itself both times. Only the Android radio was toggled: `adb shell cmd
bluetooth_manager` works without the user, and iOS has no command for it.

### End state

After all runs, both phones held the same 721 messages: 7 × 100 bursts plus 21 texts typed by hand in the
chat screen in both directions (Cyrillic and emoji included). Neither database had a duplicate
`message_id`, and `pending_ack` was empty on both.

### Found by these runs

- Android central setup failed at the first try (`subscription failed: Characteristic … is not part of the
  active GATT`). Blue Falcon's Android engine matches a characteristic by native identity, and a
  rediscovery (the iPhone's GATT database changed) replaces the native objects in place. Fixed in
  `BlueFalconRadio`: TX and RX are looked up from the peripheral's current services at each use, and the
  subscription is retried, the last time after a fresh discovery. No Blue Falcon change.
- Android uses a rollback journal, not WAL: `dt.sh pull` copies only database files that exist.
