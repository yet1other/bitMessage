# Review: R2, relaunch recovery (stuck notification lane, "service missing", session tracking)

Base `6c6fee7` (local main), uncommitted changes of the radio-engineer in
`.claude/worktrees/agent-a18cc5e24c7947aea`. I read the diff and the sources of Blue Falcon 3.8.1 from the Gradle
cache: `blue-falcon-peripheral-android` and `blue-falcon-peripheral` (sources jars), and
`blue-falcon-engine-android-android` and `blue-falcon-engine-ios` (sources jars). I also read the V1 run logs. No
device was used.

Ownership: `python3 .claude/hooks/ownership.py diff radio-engineer 6c6fee7` exits 0. The untracked files are
under `core/transport/` and `docs/drafts/`, so they are in the area too.

Checks run in the worktree (restored afterwards, checksums match):
- `:core:transport:testAndroidHostTest`: green, 53 tests in 6 suites.
- `:core:transport:compileKotlinIosSimulatorArm64`: green.
- The new tests on the base radio: 2 of 4 fail, as the engineer says (`setup failed after 15050 ms`,
  `the relaunched central never got our LINK_HELLO`).
- My mutants, against `RelaunchRecoveryTest`:

| Mutant | Result |
|---|---|
| E: hang up but never restart the server | caught |
| B: drop the `Active` check in `deliver` | caught |
| A: `track` compares by id only (the old behavior) | **survives** |
| C: `serverSessionGone(entry)` removes the id without the identity check | **survives** |
| D: `track` does not end the stale entry | **survives** |

**Verdict: merge after fixes.** Both fixes target real causes, and both regression tests fail on the old radio.
Claim 1 matches the Blue Falcon source line for line. Fix findings 1-3 before the merge. Findings 4-9 can be
follow-ups. Findings 1 and 3 are bugs between layers, and the fake cannot express them today.

Paths: `R` = `core/transport/src/bleMain/kotlin/com/yet1other/bit/transport/ble/BlueFalconRadio.kt`,
`F` = `core/transport/src/androidHostTest/kotlin/com/yet1other/bit/transport/ble/FakeBlueFalcon.kt`,
`T` = `.../ble/RelaunchRecoveryTest.kt`. Line numbers are from the worktree.

## Claims checked

| Claim | Evidence | Status |
|---|---|---|
| 1. Blue Falcon 3.8.1 keeps a stranded notification per address. Only `stop()` clears it. | `AndroidPeripheralBackend.kt:78` (`pendingNotifications` keyed by session id = address, with the comment "stays quarantined until stop/start"), `:261-268` (another token, or a passed deadline, gives `Failed(AndroidNotificationCompletionAmbiguousException)`), `:970-974` (a late `NotificationSent` sets only `expired`), `:1180-1189` (`removeSessionStateLocked` keeps the entry), `:1191-1204` (only `clearSessionStateLocked` clears it) | **Confirmed in source.** In K3 itself it is inferred, not observed: the K3 logcat has no app tags. It fits the Timeline (L12 and L13 reach `GattReady/Peripheral` but never `LinkReady`; `linkUnexpectedEvents=2`), the two ~8 s connections from `…:23:6A`, each ended by the remote with reason 19, and the third connection from `…:54:08` |
| 1. Fix: hang up, return Disconnected, restart once | `R:504-544` | Present. "Once" holds only while the restart job runs (finding 6). The "< 3 s" recovery rests on a fake assumption (finding 5) |
| 2. Session tracking reworked | `R:338-400, 428-438` | Present and correct on reading. Blue Falcon hands the same `DefaultPeripheralSession` object to `sessions` and to requests (`DefaultBlueFalconPeripheral.kt:498-509, 593`), so comparing by object is sound. **No test covers it** (finding 2) |
| 3. Cause of K2b, K7, K8: setup held 15 s on a phone whose app is dead | In every one of the three Pixel Timelines, `ConnectStarted/Central` comes about 1 s after LinkDown, has no `GattReady`, and the next attempt starts about 15.3 s later. That matches `SETUP_TIMEOUT_MS`, not the 10 s connect timeout | Setup was held 15 s: shown. "Our service is missing" is inferred, as the engineer says |
| 3. Fix: fail at once on a finished discovery | `R:254-268` | Present. The end-to-end gain is not shown and may be small (finding 3) |
| 4. The tests fail on the old radio. Mutants M1-M5 caught | Rerun: 2 of 4 fail on base | Confirmed for claims 1 and 3. Claim 2 has no killing test: mutants A, C, D survive |

## Findings

### 1. Major: the GATT server restart leaves every other central connected to a dead server
`R:531-544` (`retireNotificationLane`). `F:87-93` models it without testing it.

In 3.8.1, `stop()` closes the native server without `cancelConnection`. `closeCurrentGattServer` clears
`targetsBySession` without `retire()`, and only `retire()` or `disconnect()` cancel a connection
(`FrameworkAndroidBluetoothStack.kt:273-292, 396-414`). The new server is not told about connections that already
exist. Blue Falcon ignores events from a session that is not in `connectedSessions`, so a write without response
from such a central is dropped silently.

Our side: each closed session emits `Disconnected`, and the link is gone. The central's side: the BLE connection is
still up, so it gets no disconnect callback. Its link stays Ready, its writes vanish, it gets no notifications, and
it learns of the loss only from the reader's silence timeout (`silentAfterMs = 45_000`,
`DefaultLinkManager.kt:49`). Its hop acks and deliveries stall for that time.

The comment at `R:528-529` and `docs/areas/radio.md` say "the restart ends every other session". That is true only
on our side.

With two phones the Pixel rarely has another session, so the effect in M2 is small. It matters from M3 on, and the
fix is cheap: before `stop()`, call `disconnect()` on every Active session (under `peripheralLock`), so each
central reconnects after its backoff.

Test that shows it: `FakeServer` with two centrals, A (healthy, subscribed, Ready) and B (stranded). Make `stop()`
keep `connected = true` (as now) and make writes from a pre-restart connection disappear after `start()`. Then
assert that A sees its connection end within about 1 s of the restart. Today A stays `connected` for the rest of the
test.

### 2. Major: the session-tracking rework (claim 2) has no test
`R:338-374, 395-400`. Mutants A, C and D survive `T`.

In the fake, `drop()` closes the session and removes it in the same step. So the old entry is always gone before
the new session arrives, and the cases the rework exists for never happen:
- one conflated `sessions` emission that holds the new session of an address whose old session is still tracked;
- a write from the new session before the list update, while the old entry is still in the map;
- the old entry's watch finishing after the new entry is tracked. It must neither remove the new entry nor emit a
  `Disconnected(Session(id))` after the new `PeripheralReady(Session(id))`.

The ref `Session(id)` is the same for both incarnations, so an ordering mistake here kills the new link. That is
the K3 symptom again, from a different cause.

Tests that show it:
1. Old session A1 is still in the map and Active. Emit `sessions = {A2}` (same id) in one step. Assert one
   `Disconnected`, then one `PeripheralReady`, and that A2's HELLO gets an answer. This kills mutant A.
2. A write from A2 arrives before the `sessions` update. Then A1 closes. Assert that A2's link stays Ready. This
   kills mutants C and D.

### 3. Major: "service missing" may not shorten recovery once link backoff is counted, and the reason is lost
`R:268` (the `check`), `R:236` (the reason sent), `LinkReducer.kt:358-376, 410-418`

On the dead address, a central link never had a hello, so `lost()` keys its backoff by `Ref(address)`. Each fast
failure adds an attempt. `backoffDone` reconnects as long as the stale sighting is under 60 s old. Against a dead
app, the Pixel now tries at about +1.4, +2.8, +4.8, +9.2 s (backoff 1, 2, 4, 8 s, plus about 0.4 s per attempt).
The iPhone relaunches at about +10-12 s with the same address, and `Ref(address)` is then in an 8 s wait. Its
fresh advertisement only updates `lastSeen` (`admits` refuses), so the next attempt comes at about +17 s.

On base it was one 15 s attempt and then a 1 s backoff, about +16.3 s (the K2b measurement). So on the Pixel's
central path R2 may be no faster. The gain the comment claims (`R:265-267`: the relaunched app can now connect to
us) depends on the iPhone's own connect fitting between the short attempts. No test covers that.
`aConnectToAPhoneWhoseAppIsNotRunningIsReleasedAtOnce` checks one radio attempt only.

The device run cannot settle it either. `check()` throws `IllegalStateException`, and `GattFailed` carries
`e::class.simpleName`. So "service missing", "characteristics missing", "tx missing", "disconnected" and
"subscription unsupported" all report the same reason. Only `Log.d` has the message.

Fixes:
- Report `GattFailed(ref, "service missing")` as its own reason.
- Decide the policy in the link manager. For example, "service missing" removes `lastSeen[ref]` (or does not
  escalate the backoff), so the next connect waits for a fresh advertisement of our service. A dead app does not
  advertise it, and a relaunched one does.

Test that shows it: a link-manager test over `FakeEngine`. Kill the app at t=0 (`appRunning = false`), relaunch at
t=10 s with the same address, then emit an advertisement. Assert our central link is Ready before about 13 s.
Today expect about 17 s.

### 4. Minor: the failure is matched by simple class name, and the test cannot catch a rename
`R:524-525`, `F:57-58`

There is no typed way. The class is `internal` in the Android source set, `NotificationResult.Failed` takes any
`Throwable`, and the session has no "lane retired" state. Matching the name works in 3.8.1, but:
- The fake declares its own class with the same simple name. If Blue Falcon renames the class on an upgrade, the
  workaround stops working while every test stays green.
- R8 would rename the class. `isMinifyEnabled = false` today (`app/androidApp/build.gradle.kts:63`), but nothing
  guards it.

Fixes:
- Make the test use the real class: `Class.forName("dev.bluefalcon.peripheral.android.AndroidNotificationCompletionAmbiguousException")`
  is on the `androidHostTest` classpath, and `internal` is public on the JVM. Let the fake throw an instance made
  by reflection, or at least assert that the class exists with that simple name.
- Add a message check as a second key (the message contains "retire the ambiguous native callback lane").
- Add a `-keepnames` rule for that class next to any future minify switch.
- Consider hanging up the session on **any** `NotificationResult.Failed`. That closes the open item in
  `docs/areas/radio.md` (a failed write leaves the connection open) without depending on the name. Restart the
  server only for the recognized class.

### 5. Minor: the "< 3 s" in the K3 test rests on an assumption about Android's `cancelConnection`
`T:62`, `F:136-140`

In the fake, `session.disconnect()` drops the central's connection at once. On the Pixel, a second GATT server
(GMS, `serverIf=63` in the K3 logcat) is also connected to the iPhone. `BluetoothGattServer.cancelConnection` only
drops our app's hold on the link, and the link may stay up while GMS holds it. The real `disconnect()` also returns
before Android confirms anything (`AndroidPeripheralBackend.kt:371-389`).

If the iPhone does not see the hang-up, K3 recovery is one hello timeout (about 8 s per connection in the K3
logcat) plus backoff. That is still far better than 36 s, but it is not "< 3 s".

Validation should measure it. Fix the fake's header to list it as an assumption.

### 6. Minor: the restart guard is not atomic and has no rate limit
`R:535-543`

`serverRestart?.isActive` is checked, then set, outside any lock. Two link writers that fail together (two
sessions, or a retried write) can both launch a restart. The second one runs after the first under
`peripheralLock` and ends the sessions of centrals that already reconnected.

There is no minimum interval either. Blue Falcon also returns this exception on a **live** session once its own
completion passes the 10 s deadline (`:265-268`: Busy first, then Ambiguous). So a congested central can trigger
a restart every reconnect cycle, and each restart ends every link.

Fix: guard with a `Mutex` or an atomic flag, and allow at most one restart per N s (for example 30 s). Inside the
window, only hang up.

Test: two sessions strand at the same virtual instant, and `server.stops == 1`. A second strand 2 s after the
restart hangs up without a second `stop()`.

### 7. Minor: a failed `stop()` leaves the GATT server down for good
`R:539-541`

If `stop()` throws, Blue Falcon leaves the state `Failed`. `start()` then throws `PeripheralLifecycleException`
(it starts only from `Stopped`, `DefaultBlueFalconPeripheral.kt:233-241`). That failure is logged as "advertising
failed", and nothing retries while `wantAdvertising` stays true. `startAdvertising` handles this state, but the
restart does not.

Fix: share the body of `startAdvertising` (check the state, stop, start), and retry or report the failure.

Test: a `FakeServer.stop()` that throws once must still end with `state == Running`.

### 8. Minor: a narrow window where `PeripheralReady` can follow the session's own end
`R:351-374, 428-436`

- `deliver` checks `Active` and then calls `track`. If the session closes in between, the new entry's watch calls
  `serverSessionGone` → `linkEnded`, which emits nothing because nothing was reported yet. Then `deliver`'s
  `reportReady` emits `PeripheralReady` for a dead session. The result is a zombie link until the 5 s hello
  timeout.
- `entry.watch` is assigned after the map insert and outside the lock. A `serverSessionGone(entry)` in that gap
  cancels `null`, and the watch launched afterwards keeps running on an entry that was removed. Its subscription
  collector can still emit `PeripheralReady`.

Both windows are microseconds wide on a multi-thread dispatcher, so this is low risk. Fix: in `reportReady`, report
only if `sessions[id] === entry` and the session is Active, checked under `stateLock`.

### 9. Minor: places where the fake departs from 3.8.1
`F:128-134, 87-93`

- `notify` returns Ambiguous before the subscription and state checks. The real backend checks connected, mode,
  subscription and length first.
- It does not model the same-session case (Busy until the 10 s deadline, then Ambiguous).
- It closes a session synchronously on `disconnect()`. The real session closes only on Android's callback, or on
  `stop()`.
- It does not model findings 1 and 5.

The K3 and K2b/K7/K8 regressions are modeled correctly for what they claim. Put the list above in the header
comment so later readers do not take the fake as ground truth.

### Notes (no change needed for the merge)
- Link semantics and ADRs: unchanged. `notifySession` returns `Disconnected` instead of `Failed`. The writer
  treats both as `!= Sent` (`DefaultLinkManager.kt:239-241, 274`). The extra `Disconnected` event is absorbed by
  `lost()` (`LinkReducer.kt:363`). LINK_ACK, the reducer, ADR-028/029/030 and the hello flow are untouched.
  Recording the decision in `docs/areas/radio.md` is enough. The cross-device effect of a restart (finding 1)
  belongs in the stability document once it is fixed.
- R1 `ScanLoop`: no interaction. The restart touches only the peripheral (`peripheralLock`). Android does not
  limit advertising starts the way it limits scan starts. `startAdvertising` and `stopAdvertising` serialize
  correctly with the restart through `peripheralLock` and `wantAdvertising`.
- "Service missing" in a healthy case: the risk is low. Neither engine's `serviceDiscoveryUpdates` replays (replay
  0, `AndroidEngine.kt:78`, `AppleEngine.kt:119`). Android discovery is atomic per database. Stale callbacks are
  filtered by gatt ownership. A connect that follows an advertisement means the peer has already added the service.
  The open case is a connect during the peer's own GATT server restart (finding 1, on the other phone). It ends in
  a fast failure and a retry, which is fine. The Apple engine does not handle `didModifyServices`, which was
  already true on base.
- Issue draft: accurate against the source. One correction: on a new token the failure is immediate, whatever the
  deadline (`:262-263`). Before the deadline, a late `NotificationSent` for the old connection would still clear
  the entry, so "until stop()" is strictly "until stop(), or a late callback within 10 s". Also, the "only because
  the address had changed" in the draft and the pitfall line "iOS rotates about every 15 min, not on relaunch" sit
  oddly together: K3 shows a new address 30 s after the relaunch. Say the rotation is observed and its timing is
  unknown.
- B4 (the one-sided hello): I agree it is a real bug. The radio's notification collector (`R:142-149`) emits
  `SegmentReceived` as soon as `centrals` has the ref, and the setup coroutine emits `CentralReady` only after the
  subscription returns. The reducer then drops a Hello in Connecting or GattSetup as unexpected
  (`LinkReducer.kt:302`). A per-connection buffer in the radio, flushed after `CentralReady`, keeps the reducer as
  it is. I would put it in M2 as its own small task (R3), not in R2: the K rows recover in 20-25 s against a 30 s
  limit, and B4 adds 5-8 s.
- The D-run 5 s handshake fallback: I agree it can wait for the M3 interface. It is protocol-owned, and recovery
  stays under 11 s.

## For validation (after the fixes)
Repeat K2b, K3, K7 and K8. Capture the app's `BleRadio` tag in logcat, so that "notification lane stuck" and
"service missing" can be seen directly. Record:
- whether the iPhone sees our hang-up at once (finding 5);
- the Pixel's central attempts against the dead address and when they happen (finding 3).

## Re-review 2026-12-08

Same worktree and base (`6c6fee7`). The fix round also changed `core:transport` common code: `BleRadio.kt`,
`LinkReducer.kt`, `DefaultLinkManager.kt` and `LinkReducerTest.kt`. All of it is in the radio area.

Checks run in the worktree. Everything was restored afterwards, and the checksums of all 9 changed or untracked
files match.
- `testAndroidHostTest` (all modules): green.
- `:core:transport:compileKotlinIosSimulatorArm64` and `compileTestKotlinIosSimulatorArm64`: green.
- My three surviving mutants, rerun against the new `RelaunchRecoveryTest` (11 tests). Each is now killed by one
  test:

| Mutant | Result |
|---|---|
| A: compare by id only | killed |
| C: remove the entry without the identity check | killed |
| D: never end the stale entry | killed |

- `mutants.log` from the engineer is consistent with this. Its mutant M10 ("the reducer keeps the sighting") fails
  with "Ready 16200 ms after the kill". That is the backoff escalation that finding 3 predicted, now measured.

**Verdict: merge.** Findings 1, 2, 3, 4, 6, 7 and 9 are fixed, and each has a test that fails without the fix.
Findings 5 and 8 are recorded as open in `docs/areas/radio.md`. Finding 5 needs the device run, and finding 8 is a
microsecond window. Three small items remain below. None of them blocks the merge.

### Status of the first-round findings

| # | Status | Evidence |
|---|---|---|
| 1 | Fixed | `restartServer()` hangs up every Active session before `stop()`. `theRestartHangsUpEveryOtherCentralSoItReconnects` |
| 2 | Fixed | Two session tests, plus mutants A, C and D (above) |
| 3 | Fixed | `SERVICE_MISSING` reason, `LinkEvent.GattFailed(serviceMissing)`, `forgetSighting`. `aRelaunchedAppOnTheSameAddressIsLinkedSoonAfterItsFirstAdvertisement` (Ready under 13 s after the kill, at most 2 attempts on the dead app), and 2 reducer tests |
| 4 | Fixed | The fake throws the real class, loaded by reflection, so a rename now breaks the tests. The message text is a second key. Any `NotificationResult.Failed` and any failed central write hang up |
| 5 | Open, documented | Needs the device run |
| 6 | Fixed | `restartGuard` Mutex, one restart per 10 s. `strandedLanesTogetherRestartOnceAndOnlyOncePerWindow` |
| 7 | Fixed | 3 attempts, 1 s apart. `aFailedStopDuringTheRestartIsRetried` |
| 8 | Open, documented | Low risk |
| 9 | Fixed | The departures are listed in the fake's header |

### Answers to the coordinator

**1. Forgetting the sighting is a change to a documented transition. It needs a line in `04-state-machines.md`,
not an ADR.**

The states and edges are the same. But the guard of `Backoff --> [*]: device not seen for 60 s`
(`04-state-machines.md:30`) now also fires 1 s after a GattSetup failure with "service missing", for a device we
saw a second earlier. `GattSetup --> Backoff` (line 17) gains an action: "service missing: forget the sighting".
Someone reading 04 alone would predict a retry on the old sighting.

No ADR fixes the backoff policy (I grepped `adr/`), so no ADR is needed. The edit is lead-only: suggested text
`GattSetup --> Backoff: ATT error / timeout 15 s / service missing (sighting forgotten: Backoff then ends at its
timer without a reconnect)`.

Can it strand a healthy peer? Not while the peer advertises our service where we can hear it:
- `emit(GattFailed)` re-arms `Sightings` for that ref (`onLinkLost`).
- The ScanLoop scan runs without a break: the reducer starts it only on Start and on adapter on, and nothing new
  here restarts it, so the R1 start limit is not touched.
- The next `Discovered` reaches the reducer within the 2 s `Sightings` throttle. If it comes during the 1 s
  backoff, `lastSeen` is fresh and `BackoffDone` connects. If it comes later, the backoff has already ended and
  `admits` connects.

So a peer whose database was briefly incomplete (app starting) costs at most about 2 s after it publishes the
service. A starting app adds its service before it advertises, so a connect that follows an advertisement is not
exposed to this at all. Only a connect on an old sighting is.

The case that can strand: a peer that runs but whose advertisement we cannot see, such as an iPhone app in the
background (the service UUID goes to the overflow area, which a software UUID filter on Android does not see).
After "service missing" we would wait for an advertisement that never comes. Before, we retried on the old sighting
for up to 60 s. A running app keeps its service published, though, so "service missing" from a running background
app needs a second fault, and the iPhone can still connect to us as central. Not an M2 case (both apps in the
foreground). Worth one line in the radio pitfalls for the background work later.

**2. Busy is not a failure in 3.8.1, and hanging up adds no link churn.**

`NotificationResult.Busy` is its own result. The radio waits on readiness and retries. Only the exhausted loop
returns `WriteResult.Failed("busy")`, and that path is not hung up (item b below). On the central side,
`Backpressured` is also retried, and only 20 exhausted attempts become `Failed`.

The `Failed` results that can be transient in 3.8.1 are "Android rejected the GATT notification" (a non-SUCCESS
from `notifyCharacteristicChanged`) and "notification target is unavailable" (a race with a disconnect). Before this
change, the link manager already dropped the link on any non-`Sent` write (`DefaultLinkManager.kt:239-241, 274`).
Hanging up changes only the connection: a zombie session becomes a clean reconnect. The number of link drops on a
healthy link is the same as before.

**3. The 10 s window: I agree, for M2.** My 30 s was against restarts that end many links.
- With two phones, a restart costs only the stuck central's link, the one already lost.
- Inside the window, the stuck central only gets hung up, and its own backoff grows (1, 2, 4 s ...).
- A strand right after a restart therefore recovers at about the first reconnect after 10 s, around 15-17 s.
  With 30 s it would be past 31 s, over the M2 limit.

Revisit in M3, where one restart ends every central's link. Optional improvement (item c below): when a strand is
only hung up, schedule one restart for the end of the window instead of waiting for the central's next attempt.
That removes the dependence on its backoff.

**4. Yes.** I ran mutants A, C and D myself against the new tests (table above). All three are killed.

### Remaining items (none blocks the merge)

a. **Minor (doc, lead).** Add the `04-state-machines.md` line from answer 1. The radio.md line "states and
   transitions unchanged" should say "the guard of the Backoff exit changes".

b. **Minor.** `notifySession` (`BlueFalconRadio.kt`, after the `repeat` loop) returns `Failed("busy")` without a
   hang-up, and `NotificationResult.Unsupported` returns `Failed("unsupported")` without one too. Both still leave
   the K3 shape (link dropped, session kept). Unsupported is the case where `deliver` opened a link before the CCCD
   write. Then `reportedReady` stays true, and the later subscription does not report Ready again. Hang up there
   too, for "any failure" to hold.
   Test: a session that writes its HELLO before subscribing, so our HELLO gets `Unsupported`. Assert the central
   sees a disconnect.

c. **Optional.** Schedule the deferred restart for the end of the window (answer 3).
   Test: strand at t+2 s after a restart, with a central backoff of 8 s. Assert the restart happens at t+10 s, not
   at the central's next attempt.

For validation: repeat K2b, K3, K7 and K8 with the `BleRadio` tag captured in logcat. Measure:
- whether the iPhone sees our hang-up at once (finding 5);
- the "service missing" attempts, which should be at most 2 per kill;
- link Ready under about 13 s after the relaunch on the Pixel's central path.
