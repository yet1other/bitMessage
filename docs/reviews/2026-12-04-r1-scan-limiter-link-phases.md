# Review: R1, scan-start limiter and link-up phases

Base `4108afb`, uncommitted changes of the radio-engineer. Ownership check: exit 0, every file is in the area.
Reviewed by reading the diff, Blue Falcon 3.8.0 (git tag) and the Android 37.0 SDK sources, and by running tests in
a scratch copy. No device was used. "Probe" = a test I added in the copy only; each one fails on this code.

**Verdict of the first review: merge after fixes** (final verdict: see Re-check). One major finding (1). The limiter itself is correct and safe to merge.

Paths are under `core/transport/src/commonMain/kotlin/com/yet1other/bit/transport/` unless noted.

## Findings

### 1. Major: one failed connect erases the first sighting of every other device
`link/LinkUpRecorder.kt:28` (`firstSeen.clear()`), `radio/Sightings.kt:24` (`seenSinceLoss.clear()`)

Any lost link or failed connect clears the sightings of all devices, not only of the lost one. `AdvertisementSeen`
for another device is then too late, or absent. Link behavior is not affected, but the API exists only to measure.

This happens with one peer, in the planned manual run "iPhone Bluetooth off and on", if the iPhone comes back with a
new private address (seen in run B7; not checked again here). The Pixel's backoff reconnect goes to the old address
and blocks the only central slot until its 10 s timeout. Probe, one peer:

| Time | Event |
|---|---|
| 3.0 s | link lost; 4.0 s: connect to the old address starts |
| 5.0 s | first advertisement from the new address |
| 13.9 s | connect to the old address fails |
| 14.5 s | connect to the new address starts |

Published: `ConnectStarted 4000, AdvertisementSeen 14000, ConnectStarted 14500`. Expected `AdvertisementSeen 5000`.
The 9 s spent on a dead address reads as "the neighbor was not seen". That is the split this task had to make.

With several peers (M3) it also goes wrong when an unrelated peer leaves during a backoff: the probe gets no
`AdvertisementSeen` at all, where 1200 was expected.

Test that shows it: the table above in `LinkUpEventsTest`, and a second one with an unrelated `Disconnected(session)`
during the backoff of `remote`.

### 2. Minor: a sighting that arrives while Bluetooth is off survives Bluetooth on
`link/LinkUpRecorder.kt:28-33`

The clear runs before the `when` that stores the sighting, so an `Advertised` or `Discovered` handled after
`AdapterChanged(false)` stays, and `AdapterChanged(true)` does not clear it. Probe: off at 1.0 s, a late `Advertised`
(999), on at 11 s, seen at 12 s. Published `AdvertisementSeen 999`, expected 12000. It needs a late scan result, which
should be rare; not seen on a device.

### 3. Minor: after the limit is used up, Bluetooth on gives no scan until the window opens
`radio/ScanLoop.kt:55-60`

Confirmed (lead's point a). "While a restart waits, the scan that runs now goes on" is false after Bluetooth off.
Probe: app start at 0 s, Bluetooth on at 5, 10, 15 and 20 s. The start at 20 s waits until 30 s with no scan running.

Not reachable in the planned runs: it needs 4 starts in the 30 s before. A run has one start at launch and one per
Bluetooth toggle, `dt.sh` toggles about 10 s apart, and a kill empties the history. A person who toggles Bluetooth
quickly can reach it. Advertising is not limited, so the neighbor can still connect to us meanwhile.
Compared with the old code, the fifth start in 30 s is now later, but a sixth is no longer silently lost.

Should a start after an adapter change behave differently? Not needed for this merge. Two things to decide later: iOS
has no limit, so the wait there is pure cost; and Android allows 5 starts while we use 4, so one is free for this case.
Whether Android clears its count when Bluetooth restarts is unknown (the server code is not in the SDK sources).

### 4. Minor: a failed scan start is not retried for 25 minutes
`radio/ScanLoop.kt:61-72`, `bleMain/.../ble/BlueFalconRadio.kt:96-99`

If `engine.scan` throws, the loop counts a start and waits `REFRESH_MS`. Probe: first start fails, no scan 60 s later.
The old code waited the same 25 min, so this is not a regression. The new stop before each start does not make it
worse: the only restart of a live scan is the refresh, and the old refresh stopped first too. An asynchronous
`onScanFailed` is only logged by Blue Falcon, with the same result.

### 5. Minor: a reopened link has no GattReady
`link/LinkUpRecorder.kt:34-46`, `link/LinkReducer.kt:340-349`

When a neighbor sends a new LINK_HELLO on a Ready link (the iPhone as peripheral after a quick reconnect), the reducer
goes from the old link to a Ready new one in one step. Only `Ready` is published. The KDoc promises the steps "of every
link that comes up". A reader that pairs phases would pair this `Ready` with an old `GattReady`. The time is not known
to us, so documenting the gap is enough. Probe: second HELLO with another nonce; expected `[GattReady, Ready]`, got `[Ready]`.

### 6. Minor: phases cannot be matched to a link
`LinkTypes.kt` (`LinkUpEvent`)

The event has a role but no `LinkId`. Two links of one role (the peripheral budget is 2) interleave, and finding 1's
two `ConnectStarted` cannot be told apart. `LinkId` is a local counter, not an identifier of the peer.

### 7. Minor: a reducer with side effects
`link/LinkUpRecorder.kt:22-25`

Confirmed (lead's point b): `recording()` returns a `Reducer` that reads the clock, changes a map and emits. ADR-002 and
the `Reducer` KDoc say "no I/O, no clock reads". It works today: `ActorStateOwner` calls `reduce` once per event, on
one coroutine, and this wrapped reducer has no other user. Replaying events through it would publish wrong times.
The unwrapped `LinkReducer` stays pure. Accept it knowingly or add an observer to `ActorStateOwner` (lead-only file).

### 8. Minor: the order "loss first, then Advertised" is not guaranteed
`bleMain/.../ble/BlueFalconRadio.kt:209-211, 484-490`

`sighted()` decides under `sightingsLock` and sends after it. A loss sent in between puts an `Advertised` with a time
from before the loss behind it, and the recorder keeps that time. It needs the first advertisement since one loss to
race the next loss. Read in code, not reproduced: `BlueFalconRadio` has no tests. `docs/areas/radio.md` states the
order as a rule.

No deadlock: `sightingsLock` is never held during a send or together with `stateLock`. No radio event is lost: each is
sent before the lock is taken.

## Lead's questions

| | Answer |
|---|---|
| a | Confirmed, but not reachable in the planned runs (finding 3) |
| b | Breaks the letter of ADR-002, works with `ActorStateOwner` (finding 7) |
| c | Wrong with several peers, and not harmless now (finding 1) |
| d | No deadlock, no lost radio event; a late `Advertised` is possible (finding 8) |
| e | No. The first start runs at once; the 500 ms follow a start and delay only a request made in that time |
| f | Only when the start itself fails, and then for up to 25 min, as before (finding 4) |

## Claims

Confirmed:
- `ScanLoop` is the only caller of `engine.scan` and `engine.stopScanning` (grep).
- The fifth start waits until exactly 30 000 ms after the oldest; the old scan runs on, except after Bluetooth off (finding 3).
- Blue Falcon 3.8.0 on Android does not stop a running scan first, and Android answers `SCAN_FAILED_ALREADY_STARTED`
  (`AndroidEngine.scan`, `BluetoothLeScanner.doStartScan`).
- The stop after Bluetooth on does nothing: `BluetoothAdapter` clears the scan clients when the service goes down. Android 37.0 sources only.
- Android 37.0 registers a scan asynchronously, and a stop before that is lost.
- The bound clock is `SystemClocks.monotonic` in the radio, the link manager and `Timeline`.
- The sighting map was used by two collectors without a lock.
- A delayed start that fires while Bluetooth is off uses a slot (read in code).
- `FakeRadio` and `SilentRadio` are unchanged and compile.
- Tests: core:transport 43 host (rerun) and 43 iOS simulator, core:mesh 23, core:messaging 41, :sharedLogic 4, no
  failures; `checkNoKotlinRandom` and `:sharedUI:compileKotlinIosSimulatorArm64` pass. The
  core:mesh, core:messaging and :sharedLogic results came from the Gradle build cache (same inputs).
- Mutations: 4 and 6 failures as claimed. Without the reset, 3 `LinkUpEventsTest` tests fail (and 1 `SightingsTest` test
  when `Sightings` is changed too).
- `LinkEvent.Advertised` needs no ADR: it changes no transition.

No evidence:
- The old stop/start race: plausible from the old code, never shown failing (the engineer says so).
- 500 ms is long enough for Android to register a scan: no measurement.
- Android counts scan starts per app, across processes: the server code is not in the SDK sources.
- The data-race fix: no test.
- `AdvertisementSeen` at most 2 s late after a hang-up: read in code, no test.
- Everything about Android versions other than 37, and all device behavior.

## Follow-up for other owners
Nothing reads `linkUps` yet. `Timeline` (core:messaging) or core:debugtools must record it before a device run can use it.

## Re-check

**Final verdict: merge.** The major finding is fixed. One new minor finding (9) is open; it needs a reading rule for the
device runs, not a code change before the merge.

Only the fixes were checked, against the version of the first review. The production diff is `LinkUpRecorder`,
`Sightings`, the loss branch of `BlueFalconRadio.emit`, the `LinkId` in `LinkUpEvent`, and KDoc. `ScanLoop`,
`LinkReducer` and `DefaultLinkManager` are unchanged, so link behavior is too.

| Finding | Now |
|---|---|
| 1 | Fixed. My sequences are in `LinkUpEventsTest` and give 5000 and 1200 |
| 2 | Fixed, with a test |
| 3, 4, 7 | Unchanged, accepted as minor |
| 5 | Documented in the KDoc, with a test |
| 6 | Fixed |
| 8 | Unchanged, now described correctly in `docs/areas/radio.md` |

Tests: core:transport 49 host and 49 iOS simulator, no failures. The host tests of core:mesh, core:messaging and
:sharedLogic, `checkNoKotlinRandom` and the iOS compile of :sharedUI pass. The ownership check names one file outside
the area: this review, written by the reviewer.

### 9. Minor, new: `AdvertisementSeen` can be from long before the drop
`link/LinkUpRecorder.kt:49-53`

This comes from the fix of finding 1. The first version cleared everything on a loss and did not have it. If the neighbor
changes its private address while we are its central, the new address is visible but not connected (the only central
slot is taken) and not in `knownPeer`. The drop does not clear it. Probe: new address seen at 2.0 s, drop at 19.0 s,
connect at 19.6 s. Published `AdvertisementSeen 2000`, expected 19600. On a long link it can be minutes old.

The KDoc of `linkUps` says the step "is absent when that connect used a sighting from before the link loss". That is not
true here.

**Are the "link back" numbers of the device runs misleading?** Not in the usual run (two phones, one drop, same address):
the drop clears the neighbor's known addresses, and the next sighting is the first one after it. They are misleading
when the neighbor's address changed since the link came up, which is more likely with runs back to back on one long
link. How often that happens on our phones was not measured.

The error is easy to see, because the time is earlier than the drop. Rule for the validation-engineer: compare
`AdvertisementSeen` with `LinkDown` (or `Mark`) of the same phone. If it is earlier, the neighbor was already visible: count
discovery as 0 and measure from the drop to `ConnectStarted`. Never report `ConnectStarted - AdvertisementSeen` without
this check.
