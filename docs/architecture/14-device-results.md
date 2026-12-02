# 14. Device results

Measured numbers from real phones, one section per run. Each section names the date, the devices, the build
and the distance between the phones (with anything between them). The M1 run on 2026-11-27 did not record the
distance. The scripts are `scripts/device-test/dt.sh` (drives both phones) and `scripts/device-test/report.py`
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

## M2: 2026-12-01 and 2026-12-02

| | |
|---|---|
| Android | Pixel 6a, Android 17 (SDK 37) |
| iOS | iPhone 16 Pro, iOS 27.2.1 |
| Pairing | none |
| Placement | same room, both apps in the foreground; **distance: not yet given by the developer** |
| Build | debug, Noise XX sessions (ADR-029), hop ack with epoch (ADR-028 amendment), Blue Falcon 3.8.0. D9, K8, B7 and D10 at `acff8e2`; K9, B8 and B9 at `692e30a` |
| Burst | `bitmessage://debug/burst`, 100 texts, 100 ms apart; disruption about 3 s after the burst starts |

**Counted as** in M1 (`report.py`). **Phases** come from the sender's Recovery Timeline (Diagnostics): for
runs where the Pixel sends, from the `Mark` the script sets just before the disruption; where the iPhone sends,
from the iPhone's `LinkDown`. *Link* = a Ready link again, *Session* = the Noise handshake done, *Resend* = the
first message sent again. Kill and Bluetooth times are on the Mac, from `Mark`.

### Recovery runs on the final code

| Run | Disruption | Sender | Disruption ends | Link | Session | Resend | Last ack | Delivered / duplicated / lost |
|---|---|---|---|---|---|---|---|---|
| D9 | Pixel drops the link | Pixel | at once | +4.7 s | +4.9 s | +4.9 s | 5.0 s max latency | 100 / 0 / 0 |
| D10 | Pixel drops the link | iPhone | at once | n/a | n/a | n/a | 3.8 s max latency | 100 / 0 / 0 |
| K8 | iPhone app killed (+2.8 s) | Pixel | relaunched +10.6 s | +14.3 s | +14.6 s | +14.6 s | 12.3 s max latency | 100 / 0 / 0 |
| K9 | Pixel app killed | iPhone | relaunched +5.8 s | +4.9 s | +5.4 s | +5.4 s | 10.0 s max latency | 100 / 0 / 0 |
| B7 | Pixel Bluetooth off | Pixel | on +10.4 s | +23.5 s | +23.8 s | +23.9 s | 23.9 s max latency | 100 / 0 / 0 |
| B8 | Pixel Bluetooth off | iPhone | on +10.7 s | +12.7 s | +13.0 s | +13.0 s | 13.3 s max latency | 100 / 0 / 0 |
| B9 | Pixel Bluetooth off | Pixel | on +10.7 s | +13.2 s | +13.4 s | +13.5 s | 13.8 s max latency | 100 / 0 / 0 |

D10's iPhone timeline was not read (the run was stopped while the counters were copied); its latencies bound
the recovery. K9's phases start at the iPhone's `LinkDown`, which came after the kill, so they are shorter
than the relaunch time from the Mac.

**Every run recovers in less than 30 s** from the start of the disruption, and in 2-5 s from its end. The
slowest phase is always getting a link back: the handshake takes 0.2-0.5 s after the link is Ready and the
first resend follows within 50 ms. For a kill, the relaunch itself is most of it (K8: 8 s from kill to
relaunch, then 4 s to the link). B7 lost 13 s after Bluetooth came on: the Pixel connected first to the
iPhone's old private address, still in Blue Falcon's peripheral set, and waited for the 10 s connect timeout.
`692e30a` counts only new devices and RSSI updates as sightings; B8 and B9 on that build got the link back
2.0-2.5 s after Bluetooth on.

### Found by these runs (all fixed)

- **iOS keeps a stale peripheral link** (no disconnect callback on the peripheral side): a reconnecting
  Android central had two links and the old one won, 45 s to recover. The newer link from the same central now
  wins (`dfe6f39`).
- **No LINK_HELLO after a reconnect** on the iPhone (the session is reused, the subscription state lags): an
  unsubscribe ends the link (`9885d1e`), a new LINK_HELLO on a Ready link opens a new link (`1e15517`), and any
  write from a central reports its link (`acff8e2`).
- **A message waited 30 s for its end-to-end ack** because a DELIVERY_ACK was lost with the link: owed acks
  are sent again on every new session and deleted only once hop-acked (`c000a14`).
- **Android stopped seeing the peer after 30 min of scanning**: an unfiltered scan is moved to opportunistic
  mode (`regularScanTimeout`). The scan restarts every 25 min (`0338be7`).
- **No reconnect after Bluetooth on** (B5): the scan loop was still running and the restart was skipped; a
  start now always cancels and restarts it (`acff8e2`).
- **Stale private address after Bluetooth on** (B7): see above (`692e30a`).
- Earlier passes (D5-D8, K4-K7, B3-B6) ran on builds before these fixes; D6 and B5 did not recover and are
  the runs that found the last two scan bugs. Their numbers are not kept as results.

### Notes

- `devicectl` is slow: a launch by deep link takes 10-20 s and copying the iPhone's files 30-60 s, so iPhone
  timings come from its own timeline, never from the Mac.
- The iPhone must stay unlocked with the app in the foreground: M2 has no background mode.
- Only the Android radio was toggled by script; the manual iPhone Bluetooth run below is still to be done.

## Manual run: iPhone Bluetooth off and on during a send

iOS has no command to turn Bluetooth off, so this run is done by hand. It mirrors B1 and B2 above with the
iPhone's radio. Use the debug build of the milestone under test on both phones, both apps in the foreground.

1. Note the date, the build (commit), both OS versions and the **distance between the phones**.
2. On the Mac: `export ANDROID_SERIAL=<serial> IOS_UDID=<udid>`. Open the chat on both phones and check that the
   header shows "Nearby".
3. **iPhone sends.** Start the burst and a stopwatch at the same moment:
   `scripts/device-test/dt.sh burst i 100 M1 100` (100 texts, 100 ms apart; the launch takes 10-20 s before
   the first text, so start the stopwatch when the first "M1 1/100" appears on the Pixel).
4. About 3 s after the first text, turn Bluetooth off in **Settings > Bluetooth** on the iPhone. Control Center
   only disconnects accessories and leaves the radio on, so it does not test this. Write down the stopwatch time.
5. After 10 s, turn Bluetooth on again in Settings > Bluetooth and go back to the app. Write down the time.
6. Note when the Pixel shows the first new message after Bluetooth came back, and when "M1 100/100" arrives.
7. **Android sends.** Repeat steps 3-6 with `scripts/device-test/dt.sh burst a 100 M2 100`, again turning off
   the iPhone's Bluetooth; watch the iPhone's chat for the messages and the Pixel's bubbles for Sent and
   Delivered.
8. Wait until the sender shows Delivered on the last message (or 5 min), then copy the databases and count:
   `scripts/device-test/dt.sh pull <dir>` and
   `scripts/device-test/report.py <dir> M1 100 i` / `scripts/device-test/report.py <dir> M2 100 a`.
9. Add a section here: delivered / duplicated / lost for each direction, the off and on times, the time to
   the first message after Bluetooth came back, the time of the last message, and the distance.
10. Clean up: `scripts/device-test/dt.sh uninstall`, and check that Bluetooth is on on both phones.
