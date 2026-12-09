# Review: P3, hop-ack stats for check C (ADR-031, Decision item 3)

- Date: 2026-12-09
- Reviewer: reviewer
- Base: 562df9d (local main)
- Change: uncommitted in `.claude/worktrees/agent-a10a54dba1e0a8c00`
- Files:
  - `DeliveryReducer.kt`
  - `DefaultMessaging.kt`
  - `DeliveryReducerTest.kt`
  - `TwoNodeSimTest.kt`
  - `docs/areas/protocol.md`

## Evidence run
- `:core:messaging:testAndroidHostTest`: 69 tests, 0 failures. `:core:messaging:iosSimulatorArm64Test`: 69 tests,
  0 failures. I ran both myself. The engineer's "69 on each target" holds.
- `ownership.py diff protocol-engineer 562df9d`: exit 0, no file outside the area.
- Worktree: left untouched (checksums taken before the run match after).

## Answers to the lead's questions

### 1. No behavior change in delivery: holds
- The new fields are never read by a transition. `linkAcks` and `hopAckLatency` appear only where they are
  written: DeliveryReducer.kt:337-338, :355, :369 and :412.
- No effect list changes.
  - `hopAcked` still iterates the old `state.entries` and adds the same CancelTimer, Persist and StartTimer.
  - `written` delegates unchanged to `writtenEntry`.
  - `linkDropped` requeues the same entries. When nothing was dropped it now returns a changed state with no
    effects, where it used to return `state`.
  - The hop-ack timeout does the same `requeue` → `hopTimeouts + 1` → `settle`.
- ADR-028 (epoch check, requeue on link drop) and the P2 resend (`Inbox.linksChanged`, `onHopAck`) are untouched.
  `inbox.onHopAck` is still called after the offer, as before.
- State equality: `DeliveryState` gains two fields, so more events produce a state that is not equal, and
  `MutableStateFlow` emits more often. Only `diagnostics()` reads `delivery.state`, through `.value`. No collector
  of that state exists, so nothing downstream reacts.
- Hot path: each `Written` copies the `pending` map (up to 512 entries). Once the map is full, it also rebuilds it
  through `entries.drop(1).associate`. Each acked packet id copies it again (`pending - id`, DeliveryReducer.kt:158).
  - In steady state `pending` sits at 512, because packets that are never hop-acked stay in it until evicted (see
    finding 2). So every write pays the rebuild.
  - That is a few thousand map operations per packet. At BLE rates (tens of packets/s) it is well under 1 ms/s.
  - The reducer already copies `entries` on every event, so this is acceptable. If profiling ever shows it,
    replace the map with a bounded ring.

### 2. Bounded structures: yes, with one counting flaw
- `pending` holds at most 512 entries and `recent` at most 32. The maxima are scalars. Nothing grows per packet or
  per link.
- Link ids and packet ids share the stack's lifetime: one `build()` makes the link manager and the delivery engine
  together. No id restart can merge with old stats.
- The flaw is in how `recent` evicts (finding 1).

### 3. Is the latency measured honestly? Mostly
- Packet ids are random per packet (`DefaultMeshRouter.newId`), and a requeue transmits new packets. So a late ack
  of the original attempt is measured from the original write. That is honest, and
  `aLateHopAckOfARequeuedAttemptIsStillMeasured` shows it.
- Two biases are not reported in the stats (findings 2 and 3).
- The note "a few ms of collection delay" (protocol.md:30) is not measured. Both collectors run on
  `Dispatchers.Default`, which can lag under load. The lag partly cancels, since both ends are taken at collection
  time. Minor; reword it as "the collection delay of both flows".

### 4. Identifiers (§9.2): clean
- `Diagnostics` gets only counts and durations.
- Link ids and packet ids exist only inside `DeliveryState`, which nothing prints. `debug/stats` prints
  `Diagnostics.toString()`.
- Packet ids are random wire values, not message ids.

### 5. Do the tests prove the counters? The counting rules, yes
The reducer tests cover these rules:
- never-acked counting, and in-a-row counting with its reset;
- "any ack on the link stops the never-acked count";
- `ended` counted once;
- the maxima surviving;
- latency buckets and their edges (999 / 1 000 / 7 000 / 12 500), the first write time kept, a repeated ack
  counted once;
- the eviction of both maps.

The three sim tests cover the stats end to end and check that the names appear in the printed text.

What is missing:
- **No equivalence test for "no behavior change".** The claim rests on reading the code (above), and I agree with
  it. A cheap guard would be: replay one event sequence twice, once with `link`/`atMs` and once without. Compare
  the effects, and `entries` plus the old counters.
- **No test for finding 1.** `onlyRecentLinksAreKept` writes down the current rule ("evicted, not counted again")
  but does not cover a link that is still active when it is evicted.

## Findings

### 1. Minor: a long-lived link that is still active is evicted and then never counted again
- **File and line:** DeliveryReducer.kt:114-121 (`LinkAckStats.update`).
- **What is wrong:** eviction follows insertion order, and an update to an existing key keeps its place (Kotlin
  `Map.plus` keeps LinkedHashMap order). Take a link L that got its entry early and stays Ready. Once 32 other links
  have had an entry, L is dropped from `recent`.
- After that, L's next event finds `known == null`, a full map, and `L < min(kept)`. So `update` returns `this`,
  and every later hop ack and timeout on L is lost from all counters, the maxima included. The comment's premise
  "older than every link kept: already evicted" is true for ended links, not for live ones.
- **Why it matters:** this is the M3 case that C is meant to catch: a long-lived Ready link that stops taking
  frames while other neighbors' links churn. In two-phone M2 runs, 32 links with traffic inside one link's lifetime
  is unlikely, so it does not distort the M2 data. That is why it is minor.
- **Test:** call `timedOut(L1)` once, then `hopAcked(L2..L33)`, then `timedOut(L1)` three times. Expect L1 to have
  `timeoutsInARow` = 4 and `maxTimeoutsInARow` = 4. Today L1 is gone and the max is 1.
- **Fix:** evict ended links first, then the least recently updated one (remove and re-insert on update). Drop the
  "older than min" shortcut, or apply it only to ended links.

### 2. Minor: latency silently misses evicted packets, which biases the long buckets
- **File and line:** DeliveryReducer.kt:149-153 (`HopAckLatency.written`, PENDING = 512).
- **What is wrong:** packets that are never hop-acked stay in `pending` until they are evicted. These are packets
  on a dropped link, packets the peer never opened, and packets that lost the collector race (finding 3). So after
  a while `pending` stays full, and every write evicts the oldest entry.
- A packet whose ack comes after more than 512 newer writes is evicted and never counted. Those are exactly the
  slowest acks under sustained load: the `over10s` tail that N for C needs. `theLatencyKeepsOnlyRecentPacketsWithoutAHopAck`
  confirms that this happens silently.
- At about 20 packets/s, it cuts off acks slower than about 25 s. That is rare in M2, so minor.
- **Fix:** count evictions of packets that are still waiting (`hopAckLatencyUnmeasured`), so the data states what
  it is missing.
- **Test:** write 513 packets, then ack the first one. Expect `unmeasured == 1`.

### 3. Minor: a hop ack collected before its Written loses the sample and leaves a stale entry
- **File and line:** DefaultMessaging.kt:246-251.
- **What is wrong:** `mesh.written` and `mesh.hopAcks` are collected by two independent coroutines on
  `Dispatchers.Default` (`scope`, DefaultMessaging.kt:97). If the HopAcked event reaches the delivery inbox first:
  - `hopAcked` finds no `pending` entry, so the sample is lost;
  - the later `Written` inserts an entry that never clears.
- Delivery itself handles this order correctly (a Sent entry has empty `unwritten`). Only the latency is affected.
- It is unlikely, because an ack needs a BLE round trip plus 50 ms of batching. But it biases toward losing the
  fastest samples under load, when the written collector lags.
- **Fix:** document it next to the "Open" limit, or stamp the time where the event is produced. That would be
  `onWritten` in the mesh (radio-engineer area), so it is a request for another owner and optional.
- **Test:** offer `HopAcked([p], atMs = 100)` before `Written(p, atMs = 0)`. Today: no sample, and `p` stays in
  `pending`.

### 4. Minor (request for other owners): the device-test summaries do not show the new fields
- **File and line:** `scripts/device-test/run.sh:102` and `manual.sh:62` (validation-engineer area).
- **What is wrong:** the summary regex lists `hopAckTimeouts=` but none of the ten new names. The full stats file
  has them (`Diagnostics.toString()`), but the one-line run summary does not.
- ADR-031 item 3 exists to collect this data from the M2 reruns.
- **Request for the validation-engineer:** add `noHopAck[A-Za-z]+` and `hopAck(TimeoutsInARow|Latency)[A-Za-z0-9]+`
  to both regexes.

### 5. Note: what the two "never acked" counters can see
- The pitfall the engineer added to protocol.md is correct and important. The session confirmation (ADR-030) is
  hop-acked within about 1 s, so `noHopAck*` sees only links that never took a frame. The M3 "stopped consuming"
  case shows only in `hopAckTimeoutsInARow*`.
- Both are needed for C. No change asked.

## Verdict
**Merge.** Delivery behavior is unchanged (no transition reads the new state), the structures are bounded, the
stats carry no identifiers, and the counting rules are tested.

Findings 1-3 are minor accuracy issues in the instrumentation. Fix 1 and 2 before the M3 data is used to choose N.
Finding 4 is a request for the validation-engineer, needed before the M2 reruns if their summaries are to carry
the data.
