# Review: P2, owed acks on link drop + link steps in the Timeline (2026-12-08)

Base `62610b4` (local main). Uncommitted changes of the protocol-engineer in worktree `agent-a10a54dba1e0a8c00`.
Ownership check `python3 .claude/hooks/ownership.py diff protocol-engineer 62610b4`: exit 0, no file outside the area
(untracked files included).

Reviewed by reading the diff and the layers around it (`LinkUpRecorder`, `LinkReducer.hello`, `DefaultMeshRouter.send`,
`DeliveryReducer.acked`, `DebugTools`, `dt.sh`), and by running `:core:messaging:testAndroidHostTest` in the worktree,
with two mutations (each reverted; the worktree source is byte-identical to how I found it). No device was used.
The kill-simulation probe of the 2026-12-04 review lived in a scratch copy and is gone; the kill tests in
`TwoNodeSimTest` (`theReceiverKilledDuringASend…`, `theSenderKilledAfterCommitting…`) pass on this branch.

**Verdict: merge after fixes.** No blocker. Finding 1 must be fixed before merge (a CI-flaky test). Finding 2 must be
fixed before the next device run, not before the merge. The rest can follow.

## Results

| Run | Result |
|---|---|
| P2 as delivered, host, 3 reruns of `FirstContactAckTest` | **2 of 3 failed** (`FirstContactAckTest.kt:53`, "the ack was on the duplicate link that closed"). Sweep: 0 of 200 over 10 s every time; resent in 85, 83, 99 of 200 |
| P2, full host suite (engineer's run, and my first run) | 54 tests pass; iOS simulator results in the worktree: all pass |
| Mutation 1: `inbox.linkDropped(gone)` removed (`DefaultMessaging.kt:223`) | sweep fails, seed-4 test fails. The claim holds |
| Mutation 2: race guard off (`Inbox.kt:169` → `if (false && …)`) | `InboxTest.aLinkThatWentWhileTheAckWaitedForTheSessionOwnerIsCaught` fails. Sweep **passes** (0 over 10 s; resent in 101, 120). Seed-4 test failed in one run and passed in the next |

## Claims

| Claim | Evidence |
|---|---|
| Timeline records `linkUps` with own `atMs`, role, link id; format `<atMs>:<Phase>/<Central\|Peripheral>/L<id>` | Yes, `Timeline.kt:38-46`, `TimelineTest` |
| Time order by insertion; capacity 200 → 300 | Yes, `Timeline.kt:21,50-55` |
| Collector started before `links.start()`, relying on replay of 64 | Yes, `DefaultMessaging.kt:229-231`; `LinkUpRecorder.kt:15` `replay = 64`. It is `launch`ed (dispatched), so on device it may well subscribe after `start()`; the replay covers that. No double record: one collector per runtime, `build` runs once per `DefaultMessaging` |
| Same clock for `atMs` and the Timeline | Yes. `LinkUpRecorder` and the link manager use the injected `MonotonicClock`; `BlueFalconRadio` defaults to `SystemClocks.monotonic`, which is what `CommonBindings.provideMonotonicClock` returns. One process-wide `TimeMark` |
| Each ack in flight records its link; `linkDropped` resends all owed acks of that peer; race guard of 64; counter | Yes, `Inbox.kt:55-63,93-103,165-177` |
| `pending_ack` rows still deleted only on hop ack (ADR-028) | Yes. The only delete is `onHopAck`; new assertion at `TwoNodeSimTest.kt` tamper test (`owedAcks == 1`) |
| Late Delivered 203/600 → 0 | **Not reproducible as numbers.** The sim is not deterministic per seed (finding 1). "0 of 200 over 10 s" held in 5 of my runs; the 203/600 baseline I did not re-measure |
| Removing the `linkDropped` call makes the new tests fail | Yes (mutation 1) |
| Removing the race guard makes the new tests fail | **Only the unit test.** The 200-seed sweep does not catch it; the seed-4 test fails without the mutation too (finding 1) |

## Findings

### 1. Major (fix before merge): `FirstContactAckTest.anAckLostWithAClosedDuplicateLinkGoesOutAgainAtOnce` is flaky
`core/messaging/src/commonTest/kotlin/com/yet1other/bit/messaging/sim/FirstContactAckTest.kt:47-55` (assertion at :53)

The test assumes seed 4 always puts the DELIVERY_ACK on the duplicate link that closes. It does not: identity keys come
from the provider's secure random (`Primitives.kt:33,62` via `SimNode.kt:80` `vault.createIdentity()`), so the
`PeerId`s differ per run, and the duplicate rule ("keep the link whose central is the lower `PeerId`",
`LinkReducer.kt:313-327`) picks a different link per run. The seed fixes the air, not who wins.

Evidence: 3 reruns of the unmodified branch, 2 failed at :53 (`acksResentOnLinkDrop == 0`). The sweep's resend count
moves between runs (83-120 of 200) for the same seeds. CI will fail at random. The same cause makes the report's
"203 of 600" a single sample, and it means the seed-4 test does not show the race guard either way.

Fix (either): give `SimNode` fixed identity keys derived from the seed (then the seed reproduces a run), or drop the
`acksResentOnLinkDrop >= 1` assertion for one seed and instead assert over the sweep that at least one run resent and
every run was Delivered within 10 s. Test that shows it: run the class 5 times with `--rerun`; it must pass every time.

### 2. Major (fix before the next device run): the Android stats line will cut the newest Timeline entries
`Timeline.kt:21` (capacity 300), `DefaultMessaging.kt:230`; consumer `DebugTools.kt:42-45`, `scripts/device-test/dt.sh:74`

`stats` logs `Diagnostics.toString()` with the whole Timeline as one logcat line, and `dt.sh` reads it with
`grep stats | tail -1`. Android caps one log entry at about 4 KB. Before P2: up to 200 entries of ~18 chars (~3.6 KB,
already at the edge). Now each link adds 3-4 entries of ~35 chars (`123456:AdvertisementSeen/Central/L12`), and the cap
is 300: up to ~10 KB. The list is oldest first, so the cut removes the newest entries, which are the recovery after
the `Mark` that the device runs measure. iOS writes a file and is not affected.

Test that shows it: a host test that fills the Timeline with 300 link steps and asserts
`"stats " + diagnostics().toString()` stays under 4 000 bytes (it will not). Fix options: log the Timeline in chunks
(or only the entries after the last `Mark`), or write it to a file on Android as on iOS. `core:debugtools` and
`dt.sh` are outside the protocol area: a request for the lead.

### 3. Minor: a link that is Ready and gone between two samples of `links.links` gets no `linkDropped`
`DefaultMessaging.kt:214-228`, `Inbox.kt:165-177`

`links.links` is a `StateFlow` (conflated), and the collector runs on the runtime scope (`Dispatchers.Default` on
devices). The mesh picks links from `links.links.value` synchronously (`DefaultMeshRouter.kt:84`), so an ack can be
`Sent` on a link the collector never saw. If that link goes before the next sample, `before - now` never contains it:
no `linkDropped`, no resend, and the `acksInFlight` entry stays forever (no hop ack will come for it). The result is
the pre-P2 behavior (Delivered at ~31 s via the sender's ack timeout), not a regression, and unlikely in the sim
(`StandardTestDispatcher`). Same gap for `DeliveryEvent.LinkDropped` (pre-existing; delivery has its hop-ack timer).

Test that shows it: `DefaultMessaging` with a fake `LinkManager` whose `links` goes `{}` → `{L1}` → `{}` with no
suspension between, and an ack `Sent` on L1: `acksResentOnLinkDrop` stays 0. Suggested fix: instead of a per-link
call, pass the whole Ready set to the Inbox on every emission (`inbox.readyLinks(now)`) and drop every in-flight
entry whose link is not in it. That also bounds `acksInFlight`.

### 4. Minor: no counter for an ack that was not `Sent` (the engineer's open question)
`Inbox.kt:165-177`

On `Backpressure`/`NoRoute` with the session still up, the ack is not recorded anywhere and no trigger sends it
again: `linkDropped` only resends for a peer that had an entry on the dropped link, and `peerReachable` needs a new
session. It recovers through the sender: `AckTimeout` (30 s) → resend → duplicate → acked again
(`DeliveryReducer.kt:278-280`, "Duplicates are acked again"). So no message is lost and Delivered comes after
30 s + one retry. Pre-existing.

**Does not block M2.** The M2 exit (`12-milestones.md:10`) is "device kill and Bluetooth runs recover in < 30 s"; a
lost ack delays Delivered, not the message. But a device run could not tell this case apart today: add a counter
(e.g. `acksNotSent`) so the validation-engineer can see it, and plan a retry (re-offer to `owed` after the flush
interval while the peer is in `established`) for M3, where relays make `NoRoute` common.

### 5. Minor: ADR-028 states one trigger only
`docs/architecture/adr/028-hop-ack.md:77-78`

ADR-028 says an owed ack "goes out again whenever the peer is reachable". P2 adds a second trigger (link gone while
the session stays). This widens, not weakens, the rule, so no new ADR is needed, but the sentence should name both
triggers. The engineer recorded it in `docs/areas/protocol.md`; the ADR is lead-only.

### 6. Minor: formatting
`TwoNodeSimTest.kt:161`: `fun aPhoneThatClaimsSomeoneElsesPeerIdGetsNoSession()= runTest(...)`: the space before
`=` was lost when the new test was inserted above it.

## What I checked and found sound

- **Delivered and dedup.** The receive path (`Inbox.receive` → `DeliveryEvent.Acked`) is unchanged; Delivered still
  comes only from a DELIVERY_ACK that opened end to end. Extra acks are harmless: `DeliveryReducer.acked` skips ids
  with no entry (`:258`), and the sweep asserts `deliveryUnexpectedEvents == 0` and each message shown once.
- **Row deletion.** Unchanged: only `onHopAck` deletes, and only for packet ids in `acksInFlight`. Removing entries on a
  link drop can only delay a delete (a late hop ack from a draining `Closing` link finds nothing); the resend's hop
  ack deletes the rows.
- **Loops and amplification.** `linkDropped` resends only when an entry was on that link, once per drop. The race guard
  resends only when `Sent.link` is in `droppedLinks`; the collector adds a link there only after it left
  `links.links.value`, and the mesh reads that same value when it picks a link, so the resend cannot pick it again. It
  ends after one extra send. Many peers: one `sendOwed` per distinct peer. Many owed rows: ⌈n/32⌉ packets per trigger,
  the same cost as `peerReachable`. Eviction from the 64-entry ring only weakens the guard (a missed resend), never
  loops.
- **Confinement.** `acksInFlight` and `droppedLinks` are touched only inside `scope.launch` on the Inbox's
  single-threaded owner dispatcher. Order: a `Sent` before the drop is caught by `linkDropped`'s filter; a drop while
  `session.send` is suspended is caught by the guard. Both orders are covered (`InboxTest`).
- **Timeline.** Thread-safe (`MutableStateFlow.update`), O(300) copy per entry is fine at this rate. Only link role
  and the local link counter are added; both are allowed by architecture §9.2 (no `PeerId`, address or device id).
- **Ownership.** All files are in the protocol area.

## Must fix before merge
- Finding 1.

## Requests for the lead
- Finding 2 (debugtools / `dt.sh` owner) before the next device run.
- Finding 5 (ADR-028 wording).
- Findings 3 and 4 as follow-up tasks for the protocol-engineer.

## Re-review 2026-12-08

Same worktree, still uncommitted on `62610b4`. Ownership check: exit 0. The worktree source was left byte-identical
(mutations reverted and checked with `cmp`). A temporary detached worktree at `62610b4` for the seed-11 probe was
removed again.

**Verdict: merge.** Findings 1, 3, 4 and 6 are fixed. Finding 2 (Android stats line) and finding 5 (ADR-028
wording) are still open, but both belong to the lead and neither blocks the merge. Finding 2 must still be fixed
before the next Android device run. New findings 7 and 8 below are minor.

### Runs

| Run | Result |
|---|---|
| `:core:messaging:testAndroidHostTest --rerun` + `checkNoKotlinRandom` | pass: 57 tests, 1 skipped (the `@Ignore`), random check passes |
| `FirstContactAckTest` + `TwoNodeSimTest`, 5 reruns | all pass; sweep identical every time: resent in 106 of 200, 0 over 3 s, max 650 ms. **Deterministic now** |
| Mutation A: no `inbox.linksChanged()` call | both `FirstContactAckTest` tests fail; 67 of 200 seeds over 3 s, max 5 550 ms (the 5 s check rescues them) |
| Mutation B: no "not Ready" check after `Sent` (`Inbox.kt:177`) | `InboxTest.aLinkThatWentWhileTheAckWaitedForTheSessionOwnerIsCaught` fails |
| Mutation C: no 5 s check (`Inbox.kt:190-191`) | `InboxTest.aLinkThatCameAndWentBetweenTwoSamplesIsCaughtByTheCheck` fails |
| Base `62610b4` + the seeded `SimNode`: the `@Ignore`d test and `bothPhonesWithQueued…` on seed 11 | **both fail on the base**: "no session reset… expected 0 but was 1" and "one handshake for the new link expected 1 but was 2". The engineer's claim holds |

Every fix now has a test that fails without it.

### Questions from the lead

**1. Loops and amplification.** No loop found.
- The mesh picks a link from `links.links.value` (`DefaultMeshRouter.kt:84`). The Inbox reads `readyLinks()`, which
  is the same `StateFlow` value, and a gone link returns `LinkGone` → `NoRoute`, not `Sent`. So a `Sent` on a link
  that is not Ready means the link left between the pick and the check. The resend picks again from a fresher value,
  and link ids never come back, so the resend sends once more and stops.
- *A link that is Ready but dying* (iOS peripheral, no disconnect callback, up to 45 s): the ack stays in flight. The
  5 s check finds the link still Ready and does nothing; it runs once per ack, not periodically. The resend happens
  when the link leaves the set. This is not a loop. Delivered then waits for the link's silence timeout or the
  sender's 30 s ack timeout, as before P2.
- *A `Sent` on a link the Inbox never saw in the set*: either it is still Ready, so it is recorded and the next
  change or the 5 s check finds it, or it is gone, so it is resent at once. Both are covered.
- *Many acks*: one 5 s coroutine per ack packet (≤ 32 ids each). The rate is bounded by the 200 ms flush, plus
  ⌈n/32⌉ per resend burst. Each coroutine is a `delay` plus a map lookup, so this is negligible. A resend creates new
  entries and new checks only when a link is gone, so the work is bounded by link losses, not by time.
- The pitfall the engineer recorded is real but only for fakes: a fake session that returns `Sent` on a non-Ready
  link loops. The production mesh cannot do that (see above).

**2. Seed 11 → 13 and the `@Ignore`.** Acceptable. Seed 11 fails on the base with fixed keys too (table above), so the
move hides no P2 regression. Before this round, random keys let seed 11 pass by luck. The `@Ignore` test documents a
real, pre-existing defect, and that is better than a flaky test. Condition: the lead turns it into a task (question 5)
so the `@Ignore` does not stay.

**3. The 5 s fallback.** Acceptable for M2. It covers only the conflation case: a link that came and went between two
samples. That case is rare on devices, and the sim's worst case without the main trigger was 5.55 s, against the
sender's 30 s. A non-conflated link-lost signal from transport (e.g. `linkLost: Flow<LinkId>`, unbounded or
replaying) would be cleaner. It would also close the same gap for `DeliveryEvent.LinkDropped`, which still uses the
difference of two samples (`DefaultMessaging.kt` links collector; delivery has its own hop-ack timer). Request for the
radio-engineer after M2, not a merge condition.

**4. Seeded keys.** These are test-only. `kotlin.random.Random(seed)` is in `commonTest` (`SimNode.kt`), which is
exempt, and `checkNoKotlinRandom` passes. No production source changed for this. One coupling: `SimNode` writes
`DefaultKeyVault`'s private entry name `identity.keys.v2` and its format. If the vault format changes, the
`check(vault.identity() is KeyVaultResult.Present)` fails loudly, so this is safe. A test-fixtures helper in
`core:vault` (`DefaultKeyVault.importForTest(bytes)` or similar) would remove the duplicated name; this is minor.

**5. The duplicate-link double handshake: which side fixes it?** The two phones resolve the duplicate at different
moments. B sees A's HELLO on the new link first, keeps it, and closes the loser. A gets that close while its own copy
of the winner is still in Hello (GattReady), so for ~10 ms A has no Ready link to B. A then resets the session at the
loss of the last link (the P1 rule), while B keeps its session.
- **Recommendation: fix it in transport, behind an interface the lead defines.** Only the link layer knows that a
  link to that neighbor is still coming up. The session layer should not learn link phases or guess with a timer. Two
  ways to do it:
  - the link manager reports "neighbor lost" only when no link to it is Ready *or* in GattSetup/Hello, and
    `SessionManager` resets on that signal instead of on "no Ready link";
  - or `LinkReducer` keeps the loser counted until the winner is Ready on this side.
  The first is the cleaner contract. The second changes what "Ready" means to the mesh: it could pick a closing link
  and get `NoRoute`.
- A `SessionManager` grace period also works, but it adds a timer whose length is a guess (the hello timeout). It also
  changes the reset rule fixed in ADR-029 and the ADR-030 amendment. Either way the reset trigger changes, so **an ADR
  amendment is needed for both options**. With the transport option it is a sentence ("loss" = no link Ready or coming
  up); with the grace option it is a new timer.
- **M2 device matrix:** this does not block M2. The cost is one extra handshake, and messages wait up to the 5 s
  fallback, on about 18 of 60 simulated reconnects. That is well inside "recover in < 30 s". But it does happen on
  exactly the kill and Bluetooth runs. The validation-engineer should know it, so that `handshakesStarted` = 2 and a
  `SessionDown` right after `LinkReady` on a reconnect are not read as new failures. Fix it in M3, before relays add
  more links per neighbor.

### New findings

**7. Minor: `acksNotSent` also counts the ordinary case.** `Inbox.kt:195-198`. When the last link to a peer goes,
`linksChanged` resends its owed acks and gets `NoSession` or `NoRoute` for each chunk, which is expected, and each one
is counted. On device runs the counter will be non-zero after every plain link loss, so it cannot show the case it was
added for (refused while the session stays). Fix: count only `Backpressure`, or one counter per reason. Test: link
drop with an ack in flight and no other link: today `acksNotSent` is 1.

**8. Nit:** `FirstContactAckTest.kt:29` `deliveredAfterMs: Long,val` is missing a space. (`TwoNodeSimTest.kt:161`
from finding 6 is fixed.)

### Still open from the first review
- Finding 2 (Android stats line over the logcat limit): lead / debugtools owner, before the next Android device run.
- Finding 5 (ADR-028:77-78 should name both triggers): lead.

### Must fix before merge
- Nothing.
