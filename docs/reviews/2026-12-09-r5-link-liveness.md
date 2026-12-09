# Review: R5, link liveness (ADR-031 B1 + B2, decision items 1, 2 and 4)

- Date: 2026-12-09
- Reviewer: reviewer
- Base: 562df9d (local main)
- Change: uncommitted in `.claude/worktrees/agent-a18cc5e24c7947aea`, plus the untracked `LinkLivenessTest.kt` and
  `PairAir.kt`
- Read against: ADR-031 (Decision 2026-12-09, Compatibility, Test plan), 04-state-machines §4.1,
  05-wire-format §5.2, 08-stability §8.1, and the 3.8.1 radio (`BlueFalconRadio.kt` on the base)

## Evidence run
- `:core:transport:testAndroidHostTest`: 101 tests, 0 failures. `:core:messaging:testAndroidHostTest`: 57 tests,
  0 failures (the messaging sims run real link managers). `:core:transport:compileKotlinIosSimulatorArm64`: green.
- `ownership.py diff radio-engineer 562df9d`: exit 0, no file outside the area.
- Mutants:
  - `mutants-r5.log` lists M1-M14 and W2, W3 and W5. M9 and M11 hit a compile error in that run, so they count
    only from `mutants-r5b.log`, where both are killed.
  - With that, all 17 are killed. Every killing test is one that exercises the mutated rule.
- Probe: I copied the inverted-roles test into a temporary file, with the iPhone peripheral modeled as the real
  radio (`Hold.Retrack`). It recovers in 7.0 s over the same connection, with `deadSessions` empty at the end
  (see finding 2). The file is removed and the worktree checksums match.

## Answers to the lead's questions

### 1. Link state machine vs §4.1 and ADR-031
- The code matches the §4.1 edges as amended on main:
  - Hello → Backoff on a reopen with no other frame in 5 s;
  - Ready → Backoff on 45 s without a frame other than LINK_HELLO;
  - Ready → Hello on a new nonce.
- The duplicate rule now lives in `confirmed()` and runs at the delayed Ready.

**Deadlock: none reachable.** B1 waits only on a link opened by `reopened`. The HELLO that triggers a reopen
always comes from a neighbor link that was just opened, which is in Hello on the normal path or opened by a dead
session. Our reopen answers with our HELLO. That HELLO takes the neighbor's normal-path link to Ready, and the
KEEPALIVE that follows is the proof. For two links to wait on each other, both sides would have to be on the
reopen path at once. That needs a Ready link to send a new HELLO, which never happens: a new nonce exists only
with a new link.

One weakness is finding 4: every further new nonce restarts the 5 s timer.

**Duplicate rule at a delayed Ready: correct.**
- A link that is still waiting is not a candidate in another link's `hello()`, because it is not Ready. So the
  other link can go Ready during the wait.
- At proof, `confirmed()` compares both, and the deterministic rule (lower central, then newer id) picks the same
  winner as before R5. The only difference is that the loser may have been briefly Ready: one extra LinkDropped
  requeue in delivery (ADR-028).
- `theDuplicateRuleRunsWhenAReopenedLinkGoesReady` covers exactly this.
- While a link waits, it also blocks a parallel central connect to that neighbor, because the budget guard checks
  "neighbor and not Closing".

**LINK_CLOSE while waiting for proof, as a close without backoff: right.**
- The ADR lists Close among the proving frames. But a Close means the neighbor took our HELLO and decided to end
  the link: a duplicate, a version mismatch or a shutdown.
- Going Ready first would announce a link (LinkUp, then KEEPALIVE, then the duplicate rule) only to drop it at
  once.
- The close reason is the neighbor's, so `lost` counts it as on purpose: no backoff. That is the same as a Close on
  a Ready link today.

### 2. KEEPALIVE at Ready
**It goes out before the first mesh frame, on both paths.**
- `SendKeepAlive` is interpreted on the owner coroutine, in the same loop iteration that publishes Ready.
- Every way to learn the new link's id runs only after that iteration:
  - `links.links`, the derived `stateIn` collector on the same serial link scope;
  - the reader's inbound frames, on the same scope.
- The mesh router, on its own dispatcher, gets link ids only from `links.links`. So the KEEPALIVE is in the Control
  queue before any Mesh `send` can succeed, and the writer sends Control first.
- `oneKeepAliveGoesOutAtReadyBeforeTheFirstMeshFrameOnBothPaths` checks the order hello, keepalive, mesh for both
  paths.

**Compatibility with 9fc76c1 peers: as the ADR's Compatibility section says.**
- An old peer ignores the KEEPALIVE (`KeepAlive -> Next(state)`).
- An idle reopen against an old peer costs one hello timeout plus a reconnect; it does not loop, because the fresh
  connection takes the normal path. `anOldBuildPeerCostsAnIdleReopenOneReconnectAndABusyOneNothing` shows both
  cases.
- No wire format change. Acceptable while the matrix never mixes builds.

### 3. B2 classification on the first segment: correct
The offsets match 05-wire-format §5.2 and `Segments.split` / `SegmentReassembler`:
- byte 0: FIRST 0x80, LAST 0x40, seq;
- byte 1: channel (Control = 0);
- bytes 2-3: length;
- byte 4: the frame's first byte, which for Control is the code (HELLO 0x01).

In Kotlin, the infix `and` binds tighter than `==`, so `segment[0].toInt() and FIRST == 0` means
`(… and FIRST) == 0`.

How each case behaves:
- Continuation segments keep the class of their frame (`liveFrame`), so a long mesh frame keeps the link alive.
  `aLongMeshFrameTricklingInOverFiftySecondsIsNotSilence` covers this.
- KEEPALIVE (0x02), CLOSE (0x04) and ACK (0x05) count as live.
- There is no Credit frame in M2: the `ControlFrame` sealed set has only Hello, KeepAlive, Close and Ack.
- A first segment with no data byte (`size == 4`) counts as live. A HELLO is never empty.
- Out-of-sequence continuations inherit the class of the last first segment. That errs toward "not live" after a
  HELLO, which is the safe side.

### 4. deadSessions
**Bounded and cleared.**
- At most one entry per peripheral session.
- Cleared by Disconnected, by PeripheralReady, when the session is reopened, by Stop, and when the adapter goes
  off.

**It cannot open a link for a session that was refused.**
- Only a Hello timeout and Silent add entries.
- Version and duplicate refusals go through Closing and Drained, which add nothing.
- `reopenDead` checks running and the adapter, as `peripheralReady` does; there is no other peripheral budget.
- A LINK_CLOSE opens nothing.

**On the real radio the map is almost never used** (finding 2). Our own hang-up always leads to
`RadioEvent.Disconnected`, which clears the entry. The radio's own re-track then opens the next link.

**The open question (a duplicate drain or a write failure is not marked dead): that is fine.**
- After a duplicate drain, the neighbor got our LINK_CLOSE and ends its side.
- A write failure hangs up through `hangUp`, which reports Disconnected.
- In both cases the radio re-tracks a session that writes again (`BlueFalconRadio.deliver` → `reportReady`).
  Marking them dead would add nothing.

### 5. The toggle
- **Inert when off.** `forceStuckReopen && …` short-circuits (DefaultLinkManager.kt:398). The only cost is
  `meshOn = linkFor(ref)?.id` per mesh frame (:366), a scan over a handful of links.
- **Release.** It is a public `LinkManager` method compiled into release builds. Nothing calls it yet (finding 1),
  and only `core:debugtools`, which is debug-only, may. Suggestion: add it to the release guard that already keeps
  debugtools out.
- **Faithful to D6? Yes, for the reopen side.**
  - The Pixel loses the HELLO that the iPhone's reopen answers with. Its mesh frames came first on that Pixel link,
    so this is the HELLO that D6's held reader lost.
  - The iPhone's waiting link then gets no frame other than LINK_HELLO. Its 5 s timeout and a fresh connection
    recover it: `aForcedStuckReopen…`, 6.45 s, 2 connects.
  - One condition: the toggle triggers only while the iPhone is sending mesh frames. The device run must start a
    burst before `drop`. (For validation.)

### 6. Tests and PairAir
**`PairAir`'s `Hold.Retrack` matches 3.8.1 exactly.** On the peripheral side, Disconnected is reported and the
connection stays; the next write re-tracks the session (PeripheralReady first). That is what `hangUp` →
`linkEnded`/`serverSessionGone` (BlueFalconRadio.kt:592-596, :418-428) and `deliver` (:456-465) do, for both a
GMS-held Android and an iOS peripheral (Unsupported).

**`Hold.Silent` does not exist in 3.8.1** (finding 2):
- a peripheral hang-up always reports Disconnected when the link was open;
- a central `disconnect` always calls `centralGone` (:478).

**False-close checks:**
- a healthy idle reopen: Ready in under 1 s, still up after 60 s;
- 2 s per frame;
- a burst of 100 frames sent the moment the central is Ready while the iPhone's link waits: all delivered in order
  on the reopened link, no close;
- 10 min idle, with 10 ms and with 10 s of delay;
- B2 with HELLO-only traffic, a KEEPALIVE at 40 s, and a trickling long frame;
- an old-build peer.

These are real enough for the link layer. The burst uses frames of a single segment. A burst of frames that span
several segments, behind a reopening HELLO, is not covered, but B2's continuation rule has its own test.

### 7. Hot path
PeerFrame is offered only when no Ready link exists, or when a passed HELLO is pending
(DefaultLinkManager.kt:353 and :370). On a Ready link the cost per mesh frame is zero. Before Ready it is one
reducer event per frame, bounded by the frames in flight. Nothing to change.

## Findings

### 1. Major for validation, not for this merge: the item 1 toggle has no caller
- **File and line:** LinkManager.kt:58, DefaultLinkManager.kt:114.
- **What is wrong:** nothing in `core:debugtools` or `DefaultMessaging` calls `debugForceStuckReopen`, so the
  devices cannot turn it on.
- Decision item 1 needs at least 3 forced D6 runs with the Pixel as peripheral, and validation cannot start them.
- **Request for other owners:** a path from the runtime to `links.debugForceStuckReopen` in `DefaultMessaging`
  (protocol-engineer), and a deep link such as `bitmessage://debug/stuckReopen?on=1` in `DebugTools`, on the
  debugtools owner. Add the method to the release guard.

### 2. Minor: the inverted-roles test models a hang-up the real radio never does; `deadSessions` is a fallback, not the production path
- **File and line:** LinkLivenessTest.kt, `aStuckCentralAndAReopeningPeripheralThatCannotHangUpRecover` (both sides
  `Hold.Silent`); LinkReducer.kt:71 (`deadSessions`) and :320 (`reopenDead`).
- **What is wrong:** with 3.8.1, our hang-up always ends in `RadioEvent.Disconnected`, which runs `forgetDead`. The
  session's next write then opens the link through `reportReady` → `PeripheralReady`, not through `reopenDead`.
  - So decision item 2 holds in production. My Retrack probe shows it: 7.0 s, 1 connect, `deadSessions` empty.
  - But the test named for item 2 exercises only the fallback.
- **A small race in the fallback:** a frame read between the hello timeout and the Disconnected that our hang-up
  produces goes through `reopenDead` and opens a link. The Disconnected then ends that link (`lost` takes
  `linkFor(ref)`), and the next write opens another. The cost is one extra HELLO, and through it one extra reopen
  on the neighbor. It converges.
- **Fix:**
  - Add the Retrack variant of the inverted test, `peripheral.hold = Retrack`, and assert under 15 s. This is the
    path the phones run.
  - Say in the KDoc of `deadSessions` that it covers a radio that reports nothing.
- **Test for the race:** in `PairAir`, give `disconnect` a 50 ms delay and let the central write every 20 ms.
  Count the GattReady events per recovery: today 2, ideally 1.

### 3. Minor: the toggle needs traffic, and it silently does nothing without it
- **File and line:** DefaultLinkManager.kt:398.
- **What is wrong:** the toggle ignores a HELLO only after a mesh frame on the same Hello link. An idle drop never
  triggers it, and nothing says so.
- **Fix:** have `Log.w` say "armed, no mesh frame yet" when a HELLO passes while the toggle is on. Validation can
  then tell a forced run from a natural one.

### 4. Minor: every further new nonce restarts the 5 s wait
- **File and line:** LinkReducer.kt:363 and :419-433 (`reopened` cancels the stale link's timers and arms a fresh
  `HelloTimeout`).
- **What is wrong:** a neighbor that sends a new LINK_HELLO every 4 s keeps a link without proof in Hello for as
  long as it keeps doing so.
- Not reachable with today's builds: the neighbor opens a new link only after our frames, and a waiting link sends
  only its single HELLO. But B1 exists to bound exactly this kind of unknown bug.
- **Fix:** carry the first reopen's deadline across chained reopens, or cap the chain at 2.
- **Test:** a waiting link fed a new-nonce HELLO every 4 s. Expect `lost` by 10 s. Today it is still in Hello at
  30 s.

### 5. Note: the burst false-close check uses frames of a single segment
- **File and line:** LinkLivenessTest.kt, `aBurstDuringAReopenLosesNothing` (`PairAir.frame` is 60 B).
- **Suggestion:** make every tenth frame 600 B, three segments at 182, to cover proof and wait across continuations
  behind a reopening HELLO.

## Verdict
**Merge.** B1 and B2 match the ADR and the amended §4.1 / §5.2 / §8.1. I found no deadlock and no false close. The
KEEPALIVE ordering holds on both paths, the B2 offsets are right, and decision item 4 is done. The mutants are
honest.

- Before the forced D6 device runs, finding 1 must be wired (other owners).
- Findings 2-4 are small follow-ups for the radio-engineer. The Retrack test (finding 2) is the most useful of
  them.

## Re-review (2026-12-09): the fold-in of findings 2-5

Same worktree, still uncommitted on 562df9d.

**What I ran:**
- `:core:transport:testAndroidHostTest`: 103 tests, 0 failures.
- iOS compile: green.
- `mutants-r5c.log`: F4a, F4b and F4c are all killed.
- Two probes, both now removed:
  - four variants on the current code;
  - two on the base 562df9d, with the production and test files put back afterwards.
- The worktree checksums match.

### The fold-in
- **Finding 2: done.**
  - `…TheRealRadio` (`Hold.Retrack`) checks recovery within 15 s on 1 connection, with `deadSessions` empty.
  - The `Hold.Silent` run stays as the check of the fallback.
  - The KDoc and radio.md now explain the fallback and the race.
- **Finding 3: done.**
  - Both logs only run when `forceStuckReopen` is true (DefaultLinkManager.kt:407). With the toggle off there is
    no log and no counter.
  - The "armed, no mesh frame" line is printed once per arming, so it causes no noise in normal use.
  - The counter is not synchronized. That is acceptable for a debug log, as the KDoc says.
- **Finding 4: done.** `reopenedAgain` (LinkReducer.kt:447) keeps the first HelloTimeout, and
  `aChainOfReopensWithoutProofEndsWithinTenSeconds` fails without the fix.
- **Finding 5: done.** Every tenth frame is 600 B, split over 4 segments, and the test checks that it arrives
  whole.

### Is OpenLink on the same link id safe? Yes
- **Writer.** `OpenLink` drops the old writer first (DefaultLinkManager.kt:175-179).
  - Before Ready, that writer holds only our previous LINK_HELLO. Nothing else is queued: KEEPALIVE is sent only at
    Ready, and `send`/`sendHopAck` refuse a link that is not Ready.
  - If the drop cuts a HELLO that spans two segments, the neighbor's reassembler throws the partial frame away at
    our next first segment. This is the same as any `OpenLink` today.
- **Reader.** It is keyed by ref, not by link id. `replacedLink` is set only for a Ready link, so it plays no part
  here.
- **Mesh and LinkDropped bookkeeping.** The id is never Ready during the chain, so it never enters `readyLinks`.
  No LinkUp, LinkDown or delivery requeue comes from it.
- **LinkUpRecorder.** It emits only on a phase change, so there is no second GattReady.
- **Frames for the previous nonce.** No stale writer or frame can attach to the link wrongly. But a frame from the
  neighbor link that took our *previous* HELLO is accepted as proof. That leads to the finding below.

### New finding R5-6 (major, not a regression): one extra LINK_HELLO starts an endless reopen loop while traffic flows
- **Where:** `LinkReducer.hello` → `reopened` (LinkReducer.kt:369) and `reopenedAgain` (:371, :447).
- **What is wrong:** a reopen answers with our new HELLO. That HELLO is a new nonce, and if it lands on a link the
  neighbor already counts as Ready, the neighbor reopens and answers with its own new HELLO, and so on.
  - With traffic, each side's mesh frames are the proof, so both sides are Ready again within one round trip, and
    the next HELLO reopens them again.
  - Nothing ever ends the loop. Each reopen drops a Ready link, so delivery requeues on every round. Its resends
    then keep the traffic going.
- **Evidence:** a linked PairAir pair receives one extra LINK_HELLO with a new nonce from the central.

  | Code | Where the HELLO is injected | Traffic | Result |
  |---|---|---|---|
  | R5 | into B, or into A | none | both sides end up waiting for proof, the first timeout ends it, and a fresh connection is stable after **6.2 s** |
  | R5 | into B, or into A | 100 ms in both directions | **2 501 reopens on each side in 90 s** (one every ~36 ms), never stable, 1 connection |
  | base 562df9d | into B | none or traffic | 1 667 reopens per minute, idle too |

  So this is a property of the reopen design that predates R5, and R5 ends the idle case. It is not a regression.
  But B1 exists to bound liveness bugs, and with traffic this one stays unbounded.
- **Where an extra HELLO can come from in R5:**
  - `reopenedAgain`: the neighbor's new link took our previous HELLO, so our answer to its new nonce is one HELLO
    too many.
  - The race in finding 2: a frame between our hello timeout and the radio's Disconnected opens link L′; the
    Disconnected ends it; then the re-track opens L″. That makes two HELLOs from us on one connection.
  - Two HELLOs crossing on a reconnect.
- **Fix (the radio-engineer's choice; possibly an ADR-031 note):** damp the reopen loop locally.
  - Example: a second reopen on the same ref within 2 s ends the link as a hello timeout does: `lost`, then
    Disconnect, then a fresh connection. D6's genuine reopens came 5-11 s apart, so this does not touch them.
  - Alternative: have a link reopened less than one HELLO_MS ago ignore a new nonce, and count it as unexpected.
- **Test:** in PairAir, link both sides, start `sendEvery(100)` on both, and offer one `Control(Hello)` with a new
  nonce to the peripheral. Expect a stable Ready pair within 10 s and at most 3 Ready events per side. Today: 2 501
  Ready events, never stable.

### Verdict
**Merge after fixes.** Fix R5-6 before the forced-D6 and burst device runs, because the reopen path they exercise
is exactly where an extra HELLO can appear. Findings 2-5 are correctly folded in, and the same-id OpenLink is safe.
If the lead prefers to merge R5 now (it is strictly better than the base, which loops even when idle), then R5-6
becomes the next radio task before validation. In that case, record the risk in the validation brief.

## Re-review 2 (2026-12-09): the R5-6 fix, reopen damping

Same worktree, still uncommitted on 562df9d. Checked against the lead's ADR-031 Decision item 5 and the §4.1 note
in the main checkout (both uncommitted).

**What I ran:**
- `:core:transport:testAndroidHostTest`: 109 tests, 0 failures.
- iOS compile: green.
- `mutants-r56.log`: D1-D5 and F4a-F4c are all killed.
- A probe of my own, now removed (worktree checksums match): one extra new-nonce LINK_HELLO, injected into either
  side, under several conditions. "Stable" means the same Ready pair until the 60 s mark.

| Injected into | Traffic | Peripheral model | Stable after | Ready events (A / B) | Connects |
|---|---|---|---|---|---|
| B | yes | Android (Retrack) | 1.05 s | 2 / 2 | 2 |
| A | yes | Android (Retrack) | 1.05 s | 2 / 2 | 2 |
| A | none | Android (Retrack) | 1.05 s | 1 / 1 | 2 |
| B | yes | iOS, not told (Retrack) | 7.05 s | 2 / 3 | 3 |
| A | yes | iOS, Silent fallback | 7.0 s | 2 / 2 | 3 |
| B | none | iOS, Silent fallback | 6.0 s | 1 / 1 | 2 |

At the end of every run, `deadSessions` and `recentReopens` were empty on both sides. Before the fix the same
probe gave about 2 500 Ready events per side and was never stable.

### Answers
- **Can the damping cause a loop or a stuck state? No.**
  - A damped end (`endedLink`) does not open or restart the window, so the window closes at most 2 s after the
    last real reopen.
  - A fresh connection starts in normal Hello with no `peerNonce`, so its first HELLO is never damped. The same
    holds for `reopenDead` → `hello()` on the dead-session fallback.
  - One cost, finding R5-7 below: an iOS peripheral that is not told the central left still has its own window
    open. The central's fresh HELLO arrives inside it and is damped once. The central then waits out its 5 s hello
    timeout and a backoff, which explains the 6-7 s and the third connect in the iOS runs.
- **Does it slow forced or real D6? No.**
  - In D6 the neighbor's new HELLOs come only from new neighbor links. Those open after a 5 s hello timeout or
    after a re-track, and real D6 showed them 5-11 s apart.
  - Under the toggle, the Pixel's link stays in Hello for 5 s without a new HELLO.
  - The forced-D6 tests still pass, and `D2` (a 30 ms window) is killed.
- **Is it keyed per ref? Yes.** `recentReopens` holds `RadioDeviceRef` values. A peer has a Remote ref (as our
  peripheral) or a Session ref (as our central), so two peers never share a window. One peer reached in both roles
  has two independent windows, which is correct, because each ref has its own link.
- **Can timers leak across Stop or adapter-off? No.**
  - Stop and adapter-off cancel `ReopenQuiet` for every ref in the set and clear the set (LinkReducer.kt:240,
    :260).
  - A stale `ReopenQuiet` that fires later only removes a ref from the set, which does no harm.
  - `Timers.start` replaces a running timer under the same key, so "restart" really restarts.
- **Do the docs match the code? Yes.** Item 5 and the §4.1 note describe what the code does:
  - both kinds of reopen open the window (`quieted` on `reopened` and `reopenedAgain`, :401, :403);
  - a further reopen inside it goes to `endedLink` (:399), the hello-timeout path (:560, :568-576);
  - the clearing is as stated.
  - One wording point: "a further new LINK_HELLO" applies only to a HELLO that *would reopen*: a new nonce on a
    Ready link, or on one still waiting for proof. A HELLO on a normal Hello link inside the window is taken as
    usual, and that is what keeps the fresh connection safe. Suggest "a further reopening LINK_HELLO" in item 5
    and §4.1.

### New finding R5-7 (minor): after a damped end, an iOS peripheral damps the central's fresh connection once
- **Where:** LinkReducer.kt:399. The window on the peripheral's Session ref outlives the link the central ended.
- **What is wrong:** the iPhone is not told that the central left, so it still counts its link Ready. The central's
  fresh LINK_HELLO arrives within the iPhone's 2 s window, so the iPhone damps it.
- **Effect:** recovery takes 6-7 s with 3 connects, instead of about 1 s. It is bounded and stays well inside the
  30 s limit.
- **Options:** accept it, or shorten the window to about 1 s. The loop round trip in the fakes was about 36 ms.
  Real BLE should be measured in the reruns before changing it.
- **Test:** the iOS rows above. Assert stable within 8 s and at most 3 connects, so a regression shows.

### Verdict
**Merge.** R5-6 is fixed, bounded and documented. The R5 set (B1, B2, items 2 and 4, findings 2-6) is ready.

Two open items:
- finding 1: the toggle must be wired by other owners before the forced-D6 runs;
- R5-7: optional.

## Re-review 3 (2026-12-09): the cancel fix and the R5-7 tests

Same worktree, still uncommitted on 562df9d.

**What I ran:**
- `:core:transport:testAndroidHostTest`: 112 tests, 0 failures.
- iOS compile: green.
- `mutants-r57b.log`: D7 and C1 are killed. C2 survives (see finding R5-8).
- Worktree: unchanged; the checksums match.

### Is the rethrow correct?
**Yes.** It rethrows from `tryWriteCentral` (BlueFalconRadio.kt:513-518) and `notifySession` (:539-541). In 3.8.1, a
`CancellationException` can only reach either place when our own coroutine is cancelled:
- **Central writes.** `AndroidEngine.writeCharacteristic` is a `suspendCancellableCoroutine`. Its result is
  delivered through `resume(...)`, never as an exception, and `invokeOnCancellation` abandons the gate operation.
- **Notify.** `DefaultPeripheralSession.notify` turns a cancel caused by the session ending into `Disconnected`:
  `close()` sets the session to Closing before it cancels `sessionJob`. It rethrows only the caller's own cancel.
  Its `finally` cancels the operation.
- **Apple side.** Apple peripheral operations convert their `withTimeout` into `ApplePeripheralOperationException`.

**No caller expects a `WriteResult` and skips cleanup:**
- The only caller is `LinkWriter.writeFrame` (DefaultLinkManager.kt:298). The writer is cancelled only by `drop()`,
  which means the reducer has already removed the link. So nothing should run after the cancel:
  - no `offer(Disconnected)`;
  - no `onWritten`; delivery requeues the frame through LinkDropped (ADR-028);
  - no LINK_CLOSE.
- The backpressure and Busy waits use `withTimeoutOrNull`, which handles only its own timeout. They now pass a cancel
  on as they should.
- **Defensive suggestion (minor, optional):** write `if (it is CancellationException) { currentCoroutineContext().ensureActive(); return Failed(…) }`. Then a
  `CancellationException` that does not come from our own job, which is possible after a future Blue Falcon update,
  would become a failed write instead of a writer that dies silently on a Ready link. A silently dead writer would
  last until the peer's 45 s silence check fires.

### Were the two `runCatching` calls rightly left alone?
**Yes.**
- **`hangUp`** (:598): it runs only after a real failure or our own decision to hang up. If a cancel arrives inside
  `session.disconnect()`, swallowing it still lets the cleanup we already chose run (`linkEnded` or
  `serverSessionGone`). The suspensions after it are cancellable, so it cannot hang.
- **`engine.disconnect` in `writeCentral`** (:501): the same reasoning. It follows a real `Failed` only, and
  `centralGone` must still run.

### Is the fake's delay honest?
**Yes.** `writeInFlightMs` is a cancellable `delay` before `Sent`. That models the suspended continuation waiting for
`onCharacteristicWrite`, which Android reports for both write types, and its cancellation.

### New finding R5-8 (minor): C2 survives, but the notify rethrow is not a no-op
- **Where:** `DefaultLinkManager.LinkWriter.run` (:260-268) together with `drop()` (:255-258).
- **What C2 misses:** before the fix, a cancelled write or notify returned `Failed`. Then `writeFrame` returned false,
  and the cancelled writer still ran `offer(LinkEvent.Disconnected(ref))`, because `trySend` does not suspend.
- **Why that mattered:** `DropLink` cancels the old writer on the same ref that a reopen (or `reopenedAgain`'s
  `OpenLink`) has just given a fresh link. So a notify in flight at the reopen sent a spurious `Disconnected(ref)`,
  and `lost(ref)` killed the *fresh* link.
- The fix removes that for both roles. But no test shows it:
  - `aCentralWriteCancelledInFlightDoesNotHangUp` checks only the radio-level hang-up;
  - PairAir's `write` throws on cancel, so it never had the bug.
- **Test:**
  - give `FakeServer` a `notifyInFlightMs`;
  - with a link manager over `BlueFalconRadio`, make the peripheral's link Ready, start a notify and hold it in
    flight;
  - deliver a reopening LINK_HELLO with a new nonce, then KEEPALIVE as proof;
  - expect the reopened link to be Ready 1 s later.
  - That would kill C2, and the same test with a central write in flight would cover C1 at link level.

### R5-7 tests
They are present and correct:
- iOS-peripheral Retrack and Silent, swept over the traffic phase, assert stable within 8 s with at most 3 connects
  (LinkLivenessTest.kt:335).
- The spacing check is `5_000..5_600` (:371), which kills a 6 s window (D7).

### Verdict
**Merge.** The cancel fix is correct and leaving the two `runCatching` calls alone is right. R5-8 (the link-level
test) and the optional `ensureActive` hardening can follow. The open items that remain for the R5 set are
finding 1 (wire the toggle) and R5-8.

## Re-review 4 (2026-12-09): the R5-8 fold-in

Same worktree, still uncommitted on 562df9d.

**What I ran:**
- `:core:transport:testAndroidHostTest`: 115 tests, 0 failures.
- iOS compile: green.
- `mutants-r58.log`: C1, C2 and C3 are all killed.
- Worktree: unchanged; the checksums match.

### 1. Is ensureActive the right check? Yes, in both blocks
The blocks are BlueFalconRadio.kt:521 and :544.
- **Our own job is cancelled:** `currentCoroutineContext().ensureActive()` throws the job's
  CancellationException. The dropped writer then ends without a `Failed`, without a hang-up, and without a
  `Disconnected` for the ref its successor now uses.
- **A cancel that is not ours:** `ensureActive()` passes, and the cancel becomes `Failed`, the same as any thrown
  error.
- **No hang-up loop on the central side.** A `Failed` hangs up, and reconnects follow the backoff schedule
  (1/2/4/8/16/30 s). Even a foreign cancel on every write cannot loop tightly.

### 2. Do the two link-level tests model R5-8? Yes
- `aReopenWhileANotifyIsInFlightKeepsTheReopenedLink`:
  - a notify is held for 300 ms;
  - at +50 ms a reopening LINK_HELLO arrives, so `DropLink` cancels the old writer mid-notify;
  - a KEEPALIVE proves the new link;
  - after 1 s the test expects a new Ready link and a session that is still connected.
- `aReopenWhileACentralWriteIsInFlightKeepsTheReopenedLink` is the same for a central write. It also checks that
  there was no hang-up (one connection).
- Both run a real `BlueFalconRadio` under a real link manager. That is exactly the scenario, and C1 and C2 are now
  killed.
- `notifyInFlightMs` and `writeThrows` are faithful:
  - each delay is cancellable, as the 3.8.1 continuation and `DefaultPeripheralSession.notify` are;
  - `writeThrows` throws once.

### 3. Is the notify variant of the foreign-cancel test needed? Not for this change
The radio code is symmetric, and C3 covers the hardening. But writing that test would expose a gap that predates
R5. On the base, the same `return WriteResult.Failed(… "notify")` is at line 536.

**Finding R5-9 (minor, predates R5): a notify that throws ends our link without hanging up.**
- **Where:** BlueFalconRadio.kt:543-546.
- **What happens:**
  - the writer offers `Disconnected(ref)`, and the reducer drops the link, but neither the radio nor
    `deadSessions` marks anything;
  - the central keeps its link Ready, and its frames find no link here;
  - only the central's 45 s silence check, which counts only frames other than LINK_HELLO (B2), ends it.
- This goes against R3's rule "hang up on every failed notify", which today covers only
  `NotificationResult.Failed`.
- **Fix:** call `hangUp(session)` before `return Failed` in that block. Only a cancel that is not ours, or another
  thrown error, gets that far.
- **Test:** give `FakeServer.Session` a one-shot `notifyThrows`, throw an `IllegalStateException`, and expect a
  hang-up plus a new link on the central's next write within 2 s.

### Verdict
**Merge.** The R5-8 fold-in is correct and its tests are honest.

Open items that remain:
- R5-9: a small radio follow-up that predates R5;
- finding 1: wiring the forced-D6 toggle, needed before the forced-D6 device runs.
