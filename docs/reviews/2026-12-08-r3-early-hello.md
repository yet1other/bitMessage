# Review: R3, early hello (B4), hang-up on Unsupported or exhausted Busy, deferred restart

Base `b8f18bc` (local main, with R2 as `3a2ffc0`). Uncommitted changes of the radio-engineer in
`.claude/worktrees/agent-a18cc5e24c7947aea`: `BlueFalconRadio.kt`, `FakeBlueFalcon.kt`,
`RelaunchRecoveryTest.kt`, `docs/areas/radio.md`. All of it is in the radio area.

I read the diff, the Blue Falcon 3.8.1 sources (Android and Apple peripheral backends, from the Gradle cache), the
engineer's mutant logs and `docs/drafts/blue-falcon-issue-stale-characteristic.md` (read only). No device was used.

Checks run in the worktree. Everything was restored afterwards, and the checksums of all 4 changed files match.
- `:core:transport:testAndroidHostTest`: green, 68 tests.
- `:core:transport:compileKotlinIosSimulatorArm64`: green.
- My probes, run against `RelaunchRecoveryTest` (17 tests):

| Probe | Result |
|---|---|
| X1: drop the identity check in `centralReady` | **survives** |
| X2: `MAX_EARLY_SEGMENTS = 0` | killed (2 tests) |
| X3: a second stuck lane inside the window restarts at once | killed |

**Verdict: merge after fixes.** The B4 fix is correct and well tested. The lock order holds, and there is no
deadlock. The deferred restart is sound. One major finding remains: the Unsupported hang-up does not do what its
comment says on iOS, and on Android it treats a lag as a fault. Fix finding 1, or narrow it as proposed, before the
merge. Findings 2-4 are minor.

Paths: `R` = `core/transport/src/bleMain/kotlin/com/yet1other/bit/transport/ble/BlueFalconRadio.kt`,
`T` = `core/transport/src/androidHostTest/.../ble/RelaunchRecoveryTest.kt`. Line numbers are from the worktree.

## Claims checked

| Claim | Status |
|---|---|
| 1. A central's notifications are held until its CentralReady, then emitted in order | Confirmed. `R:338-356`. `notificationsBeforeOurSetupEndsFollowCentralReadyInOrder` and `aPeerHelloBeforeOurSetupEndsOpensTheLink` (0 unexpected events) |
| 1. `centralEmitLock` is always taken before `stateLock` | Confirmed. It is used only in `centralNotified` and `centralReady`, and nothing takes it while holding `stateLock`, `peripheralLock` or `restartGuard` |
| 1. At most 32 held, the rest dropped with a warning | Confirmed. The first 32 are kept, so the hello (always first) is never the one dropped |
| 1. The buffer goes with the connection if it ends before Ready | Confirmed. The buffer lives on `CentralConnection`, which is unreachable once it leaves `centrals`. `notificationsHeldDuringSetupAreDroppedWhenTheConnectionEnds` |
| 1. `centralReady` checks identity | Present (`R:351`), but **untested**: probe X1 survives (finding 3) |
| 1. No change to the reducer | Confirmed |
| 2. Unsupported and exhausted Busy hang up | Present (`R:546-552, 566-567`). Busy is sound. Unsupported: finding 1 |
| 3. One deferred restart at the end of the window | Confirmed. `R:594-620`, `aStuckLaneInsideTheWindowGetsOneRestartAtItsEnd`, probe X3 |
| 4. All mutants killed except "notifications of an unknown central", untestable and harmless | That mutant is testable, and it is not harmless (finding 2). The engineer's R2 mutant ("held notifications before CentralReady") survived in `mutants-r3.log` and `-r3b.log`, and is killed in `-r3c.log` after the order test was added |

## Findings

### 1. Major: the Unsupported hang-up cannot hang up on iOS, and loses the late subscription it was meant for
`R:546-552`, `R:584-587` (`hangUp`)

When can `NotificationResult.Unsupported` happen?
- **Android peripheral (Pixel).** Blue Falcon commits a CCCD write right after it sends the write response
  (`AndroidPeripheralBackend.kt:1116-1148`, then `commitCccdWrite` `:1057`). Our central subscribes and waits for
  `Updated` before `CentralReady` and its first write (`R:296-297`). The peer's HELLO write therefore always arrives
  after the commit. A real Unsupported here needs a central that writes without subscribing. The stale-characteristic
  draft is about our own Android central's subscription failing ("not part of the active GATT"). That makes our
  setup fail; it does not make us write unsubscribed. So it is not related.
- **iOS peripheral (iPhone).** This is the real case: the subscription lag after a quick reconnect (the comment at
  `R:461-466`, device run 2026-12-01). The Apple backend answers Unsupported until `didSubscribeTo` reaches it
  (`ApplePeripheralBackend.kt:251-253`). But the Apple backend cannot disconnect a central:
  `disconnect(...) = DisconnectResult.Unsupported`, `forcedDisconnect = false` (`:66, :292-293`).

So on iOS, `hangUp` does not hang up. It only runs `serverSessionGone`, which removes our entry and cancels its
watch, the very coroutine that would have seen the late `didSubscribeTo`. The central stays connected with its link
waiting for our HELLO, and it gives up after its 5 s hello timeout. That is the same outcome as before R3, so it is
not a regression. But the comment "hang up so the central starts clean" is false on iOS, and the lag case the
change targets is still not fixed. On Android, the rare true case now costs a full reconnect (about 2-3 s) for what
may be a lag of a few milliseconds.

The fake models only Android: `disconnect()` always drops the central. That is why
`aCentralThatWritesBeforeItSubscribesIsHungUp` passes.

Fix:
- On Unsupported, first wait up to about 1 s for `TX_ID in session.subscriptions` and retry the notify. This fixes
  the lag on both platforms.
- Only then hang up.
- Where `disconnect()` returns `Unsupported`, keep the entry instead, with `reportedReady = false`, so a later
  subscription reports Ready again.

Tests:
- A fake session whose subscription arrives 200 ms after the HELLO write. Assert our LINK_HELLO goes out and the
  session stays connected.
- A fake whose `disconnect()` returns `Unsupported` (the iOS model), with the subscription arriving after the hang-up.
  Assert a new `PeripheralReady` and our HELLO. Today: nothing until the central's hello timeout.

### 2. Minor: "notifications of an unknown central" is testable and not harmless
`R:339` (`?: return@withLock`)

If a notification from a ref with no `CentralConnection` (for example a late one after `centralGone`) were emitted,
`DefaultLinkManager.kt:141` would create a `LinkReader` for it with `getOrPut`. That reader is closed only by a
`Disconnected` or `GattFailed` for that ref. Until then it offers `LinkEvent.Silent` every 45 s, and any control
frame in it counts as an unexpected event. That is a leak, not harmless. The code is right. Only the claim and the
missing test are wrong.

Test: `phone.engine.characteristicNotifications.emit(...)` for `REMOTE` with no connect, or after the connection
ended. Assert no `SegmentReceived`.

### 3. Minor: the identity check in `centralReady` is untested
`R:351`. Probe X1 survives.

Without the check, a setup that finished just as its connection was replaced emits a `CentralReady`. The reducer
accepts `CentralReady` in the Connecting phase too (`LinkReducer.kt` `centralReady`), so the new link would go to
Hello before its own setup. Our HELLO then gets `WriteResult.Disconnected` (the new connection is not ready yet),
and the link drops.

Test: hold `subscribeResultMs` long, run `connect` again for the same ref while the first setup is in its subscribe,
and let the first setup finish. Assert one `CentralReady`, for the second connection only.

### 4. Minor: emitting while holding `centralEmitLock`, and the restart after Bluetooth off

Neither is a defect. Both should be written down.
- `centralNotified` and `centralReady` call `emit` (`eventChannel.send`, buffer 1024) while holding
  `centralEmitLock`. A slow link manager therefore blocks every central notification, and every central's
  `CentralReady`, behind a full channel. The single notification collector already blocked on `send` before R3, so
  nothing new waits on anything new. No lock is taken inside, so there is no deadlock. Cancelling a setup releases
  the lock. Worth one sentence in radio.md: no other lock may ever be taken under `centralEmitLock` except
  `stateLock`.
- The deferred restart (`R:609-617`) is not cancelled on Bluetooth off. Adapter off drops links but does not call
  `stopAdvertising`, so `wantAdvertising` stays true. The restart then runs with the adapter off: `stop()`, then 3
  failed `start()` calls, and "advertising is off". When Bluetooth comes on, `startAdvertising` recovers from
  `Failed` (`R:176-188`), serialized by `peripheralLock`.
  - `stopAdvertising` is handled: `restartServer` checks `wantAdvertising` under `peripheralLock`.
  - App shutdown is handled: the job is in `scope`.
  - It is harmless, but it puts noise into the logs. Optional fix: skip the restart when
    `engine.managerState.value != Ready`.

### Notes
- **The 32-segment buffer.** It is ample. Before CentralReady the peer can only have sent its HELLO, a few segments:
  its Mesh frames wait for its own Ready, which needs our HELLO, and keepalives start after 20 s idle. A hello
  plus a burst cannot happen before our HELLO.
- **Busy.** The exhausted-Busy hang-up does not cause churn on a healthy link. Twenty Busy answers with readiness
  changing between them do not happen on a healthy link. In 3.8.1 on Android, a Busy that lasts turns into the
  ambiguous failure after 10 s anyway, which R2 already hangs up.
- **Test quality.** The tests are good. `helloOnSubscribe` emits the peer's hello before `Updated` returns. That
  covers more than the real ordering, where the hello comes after `Updated` but before our `CentralReady`. That is
  fine. The order test checks the radio's own sequence, not the link manager's asynchronous reader, which is the
  right level. `Session.busy` never changes readiness, so the test waits 20 × 5 s of virtual time. It is correct
  but slow to reason about. A comment on that test would help.
- **Link semantics and ADRs:** unchanged. The reducer and the state machine are untouched.

## For validation
- Repeat B4-type runs (Bluetooth off and on, the iPhone sends). Expect `linkUnexpectedEvents` to stay 0 and no 5 s
  hello wait on the Pixel.
- Watch the iPhone's logs for "notify unsupported, hung up" after a quick reconnect, where the iPhone is the
  peripheral (finding 1).

## Re-review 2026-12-08

The same worktree and base (`b8f18bc`), and the same 4 files.

Checks run in the worktree. Everything was restored afterwards, and the checksums of all 4 files match.
- `:core:transport:testAndroidHostTest`: green, 73 tests.
- `:core:transport:compileKotlinIosSimulatorArm64`: green.
- The engineer's `mutants-r3r.log`: 27 mutants, all killed.
- My probes against `RelaunchRecoveryTest` (22 tests):

| Probe | Result |
|---|---|
| X1: drop the identity check in `centralReady` | now killed |
| X4: `hangUp` ignores the `DisconnectResult` and always removes the entry | killed |

**Verdict: merge.** Findings 1-4 are fixed and each is tested. One minor item remains, below. It does not block
the merge.

### 1. The new `hangUp` path on iOS, and the 1 s wait

On iOS, `hangUp` now only calls `linkEnded`: `reportedReady = false`, then `Disconnected(Session(id))`. The link
manager handles a later `PeripheralReady` on the same ref cleanly:
- `RadioEvent.Disconnected` closes and removes that ref's reader (`DefaultLinkManager.kt`, `readers.remove`).
- The reducer's `lost()` removes the link, and the writer's own `LinkEvent.Disconnected(ref)` after the failed
  write finds no link (`LinkReducer.kt:363`).
- The later `PeripheralReady` finds no link for the ref and opens a fresh one.
- A reader is created only on the next `SegmentReceived` (`getOrPut`), so there is never a second reader for the
  ref.
- The entry and its watch are kept. The subscription `StateFlow` emits when TX arrives, and `reportReady` reports
  again because `reportedReady` was reset.

One theoretical gap, which predates R3: the writer reports its failure as `LinkEvent.Disconnected(ref)`, by ref and
not by link id. If the late subscription arrived in the microseconds between the radio's `Disconnected` and the
writer's own `offer`, the writer's event would end the new link. That needs a subscription to land inside a window
of microseconds. It is not worth fixing now. If it is ever fixed, the writer should report by link id.

The 1 s wait blocks nothing shared:
- It runs in `notifySession`, in that link's own writer coroutine, and holds no lock. `stateLock` is released before
  the wait, and neither `peripheralLock` nor `centralEmitLock` is held.
- Other links and the event collectors go on. Only that link's next frame waits, and at that moment it is our HELLO.
- The wait happens at most once per write (`waitedForSubscription`). A permanent Unsupported (the mode is not in the
  config) gets one retry and then the hang-up, so it cannot loop.

**Minor, remaining.** `disconnect(RadioDeviceRef.Session)` (`BlueFalconRadio.kt:484-488`) still calls
`serverSessionGone`, whatever the `DisconnectResult`. On iOS, our own hello timeout (the reducer's `Disconnect`
effect) therefore still drops the entry and its watch while the central stays connected. Then only the central's
next write re-tracks the session; a subscription change alone is not seen. Recovery still happens through that
write and the reducer's reopen path, so this is not a blocker. Make it use `hangUp` for consistency.
Test: `canDisconnect = false`, run our hello timeout, then change the subscription. Assert a new `PeripheralReady`.

### 2. The engineer's open question: a subscription more than 1 s late on iOS

I agree. Accept it for M2, and make the HELLO resend an M3 item that needs device evidence first.

The outcome is bounded, by reading the code:
- The central's HELLO went to our dropped link.
- The new link sends our HELLO. The central is still in Hello, so its link becomes Ready.
- Our link waits for a HELLO the central will not send again, and ends at our 5 s hello timeout.
- The central's next frame then opens a new link on our side (its Noise handshake follows its Ready at once).
  Our HELLO reaches a Ready central with a new nonce, and the reducer's `reopened` path answers it. Both sides
  are Ready about 5-6 s late.

Without traffic from the central, the wait is up to its 20 s keepalive. In M2 the handshake always follows. With
the minor item above fixed, the late subscription is seen even earlier.

A HELLO resend (for example, once more after about 2 s in the Hello phase) changes link timing and the reducer's
timers. It belongs in `04-state-machines.md` and needs an ADR. The wire format and the reopen path already accept
a repeated HELLO: a Ready link with the same nonce counts it as unexpected and ignores it. Before designing it,
measure how often the lag exceeds 1 s. The new log line "notify unsupported, no subscription after 1000 ms" counts
exactly that in the device runs.

## Re-review 2 (2026-12-08)

Scope: only the remaining minor item. `disconnect(RadioDeviceRef.Session)` (`BlueFalconRadio.kt:480-483`) now goes
through `hangUp`, and the `serverSessionGone(id)` overload is removed.

Checks run in the worktree. Everything was restored afterwards, and the checksums of all 4 files match.
- `:core:transport:testAndroidHostTest`: green, 74 tests.
- iOS compile: green.
- My probes against `RelaunchRecoveryTest` (23 tests):

| Probe | Result |
|---|---|
| P1: the old branch (`disconnect()` plus removing the entry) | killed by `onIosOurHelloTimeoutKeepsWatchingTheSession` (one `PeripheralReady`, two expected) |
| P2: the branch never removes the entry, even when Android hangs up | survives |

P2 is equivalent in effect, so it is not a gap (see 3).

**Verdict: merge.**

1. **Correct.**
   - The session is looked up under `stateLock`. `hangUp` then checks identity (`=== session`) before it touches the
     entry. So a new session that took the same id in between is no longer removed, which the old id-based removal
     could do.
   - Disconnected or AlreadyDisconnected: the entry is removed as before.
   - Unsupported (iOS) or Failed: only the link ends, and the watch stays.

2. **No caller relies on the entry being gone.** The callers are the link manager's `Disconnect` effects
   (`DefaultLinkManager.kt:105, 154, 166`: timeouts, the duplicate-link close, the stop path for links not yet in
   Hello) and the drain end of a closing link (`:247`, after `LINK_CLOSE`).
   - **Android:** identical to before. `session.disconnect()` answers Disconnected (cancelConnection), and the entry is
     removed, its watch cancelled, and `Disconnected` emitted if the link was reported. The only differences are
     edge cases:
     - A replaced session is spared.
     - If `cancelConnection` fails or throws, the entry is kept and only the link ends. Before, it was removed
       while the connection stayed. Keeping it is better.
   - **iOS:** after our hello timeout, a duplicate close, or `LINK_CLOSE`, the entry stays. A new link opens only
     after a new subscription or a new write. Before, a write already re-tracked the session, so the only new
     trigger is the subscription change, which is what we want.
   - **While stopped:** a `PeripheralReady` while the link manager is stopped gets `Disconnect` again (`LinkReducer.kt:274`).
     That ends the link with no new event, so it cannot loop. Stop also stops the GATT server, which closes the
     sessions, and their watches remove the entries.

3. **Covered.** The new test fails on the old branch (P1). The Android side has no test that tells it apart (P2
   survives), and none is needed. With a working disconnect the session closes, and its own watch removes the entry
   anyway. Real Blue Falcon does this later, on Android's callback. In that window a write is re-tracked either way,
   so P2 cannot be observed from outside.
