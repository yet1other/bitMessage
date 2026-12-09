# Review: R4, the LinkReader hello wait (V2 D6)

Base `9fc76c1` (local main, with R3). Uncommitted changes of the radio-engineer in
`.claude/worktrees/agent-a18cc5e24c7947aea`: `DefaultLinkManager.kt` (`LinkReader`), `FakeBlueFalcon.kt`
(`cancelConnectionHolds`), `RelaunchRecoveryTest.kt` (2 tests), `docs/areas/radio.md`. All of it is in the radio
area.

A new untracked file, `docs/drafts/adr-liveness-link.md`, appeared in the worktree during this review. I skimmed it
for context but did not review it.

I read the diff, the V2 D6 evidence (`build/device-test/runs/V2D6/`: report, stats), the mesh router, the session
manager's handshake path, and the engineer's mutant logs. No device was used.

Checks run in the worktree. It was left unchanged: the checksums of all 5 changed or untracked files match.
- `:core:transport:testAndroidHostTest`: green, 76 tests.
- `:core:messaging:testAndroidHostTest`: green, 57 tests.
- `:core:transport:compileKotlinIosSimulatorArm64`: green.

**Verdict: merge.** The fix is correct and strictly better than the old reader. In every case, the frames it drops
are frames the old reader would also have dropped, only 5 s later and while holding the peer's LINK_HELLO behind
them (argued in answer 2). The findings are minor: two robustness gaps in the same reader, one wrong sentence about
resends, and one doc line.

Path: `L` = `core/transport/src/commonMain/kotlin/com/yet1other/bit/transport/link/DefaultLinkManager.kt`. Line
numbers are from the worktree.

## Answers to the coordinator

**1a. Can a reader outlive a dropped link without a radio Disconnected?**

Readers are keyed by ref. They are closed only on `RadioEvent.Disconnected` or `GattFailed` (`L:133-140`). On every
path I traced, the radio emits one of these:
- **Our hello timeout, a duplicate-link close, the drain after `LINK_CLOSE`, `Silent`:** each ends in
  `radio.disconnect(ref)`.
  - On the peripheral side this goes through `hangUp`. Whatever the `DisconnectResult` (Disconnected, GMS-held,
    Unsupported on iOS), it ends in `linkEnded`, which emits `Disconnected` because `reportedReady` is true for an
    open link.
  - On the central side it goes through `centralGone`.
- **A write failure:** R2 and R3 hang up first, so the same holds.
- **The reopen path** (`LinkReducer.reopened`) keeps the reader on purpose. It is the one exception, and it is
  correct there: the reopen is triggered by a LINK_HELLO that this same reader just passed on, so `helloSeen` is
  true and accurate.

Only a drop decided by the reducer alone would leave a reader alive with `helloSeen` already true. I found none in
the current code. But nothing enforces it (finding 2).

**1b. Is a dropped pre-Ready Mesh frame always resent?**

Not by hop acks alone. The claim in the code comment and in radio.md ("the peer resends on its hop-ack timeout")
holds only for delivery packets, which `DeliveryReducer` requeues on a hop-ack timeout. Other packets recover
another way:
- Noise handshake packets (`SessionManager.sendHandshake` → `mesh.sendDirected`) are not tracked by hop acks. A lost
  one costs a handshake retry (`SessionTimer.Retry`).
- End-to-end acks recover through the P2 resend on link drop, or the sender's 30 s end-to-end retry.
- Bulk has no sender before M7.
- A relay in M3 is the same per-link case.

None of this is a regression: before R4 these frames were dropped too, after the 5 s wait (answer 2). Fix the
wording (finding 1).

**2. Does dropping instead of waiting lose anything on a normal first connect?** No, on either role.

The equivalence argument:
- For a ref, the reducer reaches Ready only through `LinkEvent.Control(ref, Hello)`, and only that ref's single
  current reader can offer that event.
- So a Mesh frame read while the link is not Ready, before this reader has passed a HELLO, can only become
  deliverable if a HELLO behind it in the same reader is processed.
- The old reader blocked exactly that HELLO while it waited. It therefore always timed out and dropped the frame.
  The new reader drops it at once and lets the HELLO through.
- Frames behind a HELLO that was passed but not yet taken by the reducer still wait (`helloSeen`). That is the
  normal "HELLO and first mesh frame in one burst" case, covered by `aMeshFrameRightBehindThePeersHelloIsDelivered`.

On ordering: the segments of one radio ref come in order on one ATT bearer and go through one reassembler. Our
writer writes all segments of a frame before the next frame. The peer writes its HELLO before any Mesh frame,
because its Mesh traffic starts only after its own Ready. R3's early buffer flushes the central's notifications in
order, after `CentralReady`. So a peer's HELLO and its first Mesh frame cannot arrive out of order, and cannot have
their segments interleaved.

**3. Does the fake model the GMS-held connection honestly?** Yes.

`cancelConnectionHolds` makes `disconnect()` answer `Disconnected` while the session stays Active and connected,
and notifications keep working. That matches 3.8.1, which answers Disconnected right after calling
`cancelConnection` and closes the session only on Android's callback. It also matches the D6 logs: 16
`cancelConnection` calls and no `onConnectionState` for 100.5 s, while data flowed both ways.

`sendingCentral` models the iPhone's side as the logs show it: a mesh frame per round, and a LINK_HELLO in answer to
each of our new HELLOs, through its reopen path, after that round's mesh frame.

What it leaves out: Blue Falcon eventually closes the session. That is not needed for the test.

The engineer's W2 ("never wait") and W4 ("a passed HELLO is never recorded") survived in `mutants-r4.log`. They are
killed in `mutants-r4b.log` after the burst test was added. W1 and W3 were killed in the first run.

**4. Docs and ADRs.** No document describes the reader's wait. I checked:
- `04-state-machines.md`, `05-wire-format.md` and `08-stability.md`: there is nothing on the reader, and nothing
  about Mesh frames before Ready.
- The ADRs: none mentions the reader.

So no ADR is needed. One line in `08-stability.md` would help (finding 4).

## Findings

### 1. Minor: "the peer resends on its hop-ack timeout" is true only for delivery packets
`L:322-326` (comment), `docs/areas/radio.md` (R4 line)

See answer 1b. A dropped handshake packet costs a handshake retry, and a dropped end-to-end ack costs the P2
link-drop resend or a 30 s end-to-end retry. This is not a regression. Change the wording to "Mesh frames before
Ready are dropped (they were before, after a 5 s stall); delivery packets come back on the hop-ack timeout,
handshakes on their retry".

### 2. Minor: `helloSeen` never goes back to false
`L:284, 313`

The flag means "a HELLO passed that the reducer may not have taken yet", but it stays true for the reader's whole
life. If a link is ever dropped by the reducer alone (no radio `Disconnected`) and a new link opens on the same
ref, the reader waits again behind a stale flag. That is the D6 stall again. I found no such path today (answer 1a),
but a future reducer change could add one without any test failing.

Fix: set `helloSeen = false` when a frame finds the link Ready (the `ready != null` branch). Then the flag covers
only the HELLO that has not led to Ready yet. A reopen sets it again.

Test: a reader-level test with a fake radio. A link reaches Ready through a HELLO. The reducer drops it through a
`LinkEvent` without a radio `Disconnected`. A new `PeripheralReady` opens a link on the same ref, and the peer
sends a Mesh frame and then its HELLO. Assert Ready in under 1 s.

### 3. Minor: the wait behind a passed HELLO does not end when that HELLO is refused
`L:324-326`

If the reducer refuses the passed HELLO (a duplicate tie-break → Closing, or a bad version), the link never gets
Ready. Each following Mesh frame then waits its own full 5 s, one after another, and the peer's `LINK_CLOSE` or any
later control frame waits behind them. This existed before R4, but R4 is the moment to bound it.

Fix: wait for `phase == Ready`, or for the link to be gone or Closing: `state.first { s -> s.linkFor(ref).let { it
== null || it.phase == LinkPhase.Ready || it.phase == LinkPhase.Closing } }`, and deliver only when the result is
Ready.

Test: a peer HELLO that loses the duplicate tie-break, followed by 3 Mesh frames and a `LINK_CLOSE`. Assert the
`LINK_CLOSE` reaches the reducer in under 1 s.

### 4. Minor (doc, lead-only): one line in `08-stability.md`
Add "Inbound Mesh/Bulk frames before Ready are dropped, except right behind the peer's LINK_HELLO; the sender
recovers them (hop ack, handshake retry)" next to the GATT rows of §8.1. Then the behavior the D6 fix depends on
is written in the architecture, not only in radio.md.

## For validation
Repeat D6 and D5 (the Pixel as peripheral, the iPhone sending). Expect the Pixel to be Ready within about 2 s of
the first iPhone write after the drop, even while `cancelConnection` is held (16 calls, no callback, as in V2 D6).
Count "mesh frame before the link is Ready, dropped" in the Pixel's debug logcat.

## Re-review (2026-12-08)

Scope: only the changes for findings 1-3. The worktree is uncommitted on 9fc76c1. Files: `LinkReader` in
`DefaultLinkManager.kt`, `docs/areas/radio.md`, and the new `LinkReaderTest.kt` in `core/transport/src/commonTest`.
Finding 4 was done by the lead in main.

Evidence:
- `:core:transport:testAndroidHostTest` is green: 78 tests, 0 failures. I ran it myself.
- `ownership.py diff radio-engineer 9fc76c1`: exit 0, no file outside the area.
- In `mutants-r4c.log`, W1-W6 are all killed, and each one fails on the test the engineer named; the log ends
  with the file restored.
- I added a probe test for the reopen burst and then removed it; the checksums match.

### Answers

**1. Is the wider clearing safe? Yes.** The worry was that a Ready state could belong to an older link while a
new HELLO is still pending. That happens only on the reopen path, and there it does no harm:
- A HELLO on a Ready link with a new nonce goes through `LinkReducer.reopened` (LinkReducer.kt:346-356). That
  function removes the stale link, creates the fresh one, and runs `hello()` on it, all in one reducer step. The
  fresh link comes out Ready, or Closing if it loses a tie-break. It never stays in Hello.
- So the frame after the HELLO can see only three states: the old link Ready, the fresh link Ready, or Closing.
  It never sees a Hello-phase link that would need the flag.
- Clearing on a stale Ready therefore drops nothing. A Close or Credit frame does no harm either: the reducer
  takes the HELLO before it, because both go through the same inbox in order.

A new connection on the same ref after a radio `Disconnected` gets a new `LinkReader`
(DefaultLinkManager.kt:137-141), whose flag starts false. A stale flag from the old reader cannot cross over.

The probe confirms this. I sent a burst on the Ready link 1: a HELLO with a new nonce, a KEEPALIVE, two Mesh
frames, then one more Mesh frame later.
- Result: inbound = [1, 1, 2], and link 2 is Ready. Nothing was dropped.
- The two burst frames went out under the stale id 1, because the reducer had not yet taken the HELLO.
- That was already true before R4: the old wait also returned the old Ready link at once.

New finding R4-5 (minor, predates R4, not a blocker) comes out of this probe; it is below.

**2. Is the stated limit acceptable? Yes.** The flag stays set only when a link reaches Ready and then drops
before any further frame arrives.
- Every drop today goes through `radio.disconnect`, and then a radio `Disconnected` follows: hello timeout,
  Silent, a duplicate or drained close, or a write failure via hangUp (R2/R3). That `Disconnected` replaces the
  reader. The reopen path sets the flag again itself, correctly.
- So no path today reaches the stale case.
- If one did, the cost is the old behavior, once: one link lost to a hello timeout, then `Disconnected`, then
  a new reader.
- No change needed. Keep the limit in the KDoc of `helloUsed`.

**3. Is the gone-or-Closing exit correct? Yes.** A frame is delivered only when the link is Ready, so it never
reaches a refused link. Version and duplicate refusals go to Closing first, and the hello timeout removes the
link.

One assumption is not stated in the code. The "gone" exit treats `linkFor(ref) == null` at the start of the wait
as "refused". On a first connect as peripheral, the link exists only after the reducer has taken
`PeripheralReady` (LinkReducer.kt:274-285).
- This is safe today because of two facts. First, the radio emits `PeripheralReady` before that session's
  segments. Second, the owner and the reader share a FIFO single-thread dispatcher
  (`Dispatchers.Default.limitedParallelism(1)`, DefaultMessaging.kt:77). Together these mean the actor takes
  `PeripheralReady` before the reader runs.
- `aMeshFrameRightBehindThePeersHelloIsDelivered` covers it under the same ordering.
- Before R4, the reader simply waited in this case. Now it would drop the frame if either fact changed.
- R4-6 (minor): say this in the comment, or exit on "gone" only after the link was seen during the wait.

**4. Do the tests cover it? Mostly.**
- `aNewLinkOnTheSameRefDoesNotWaitBehindAHelloAlreadyUsed` kills W5.
- `framesBehindARefusedHelloDoNotWait` kills W6. But it asserts that the losing link is already gone
  (`phase == null`) right after its HELLO, so it covers the "gone" exit only. The Closing exit is not covered: a
  mutant that exits on Ready or gone, but not on Closing, would likely survive.
- R4-7 (minor): add a case where the link stays Closing (a writer that has not drained) while its Mesh frames
  arrive.
- No test covers the reopen burst. The probe above would do as a test: assert that nothing is dropped and that
  the fresh link is Ready.

Finding 1 (the wording) is fixed. The comment and `radio.md` now say what comes back and how: delivery packets
on the hop-ack timeout, handshake messages on the handshake retry, receipts on P2's resend or the 30 s retry, and
Bulk has no sender.

### New minor findings
- **R4-5 (minor, predates R4).** File: DefaultLinkManager.kt, the Mesh/Bulk branch of the reader.
  - What is wrong: frames in the same burst as a reopening HELLO are emitted under the stale `LinkId`. The reducer
    then sends `DropLink` for that id.
  - Effect: a hop ack for such a frame goes to a dropped writer (`sendHopAck` returns quietly). The sender then
    resends after its hop-ack timeout.
  - Evidence: the probe above.
  - Test: the reopen burst, asserting the `LinkId` of the inbound frames. This is not for this change; it
    belongs with M3's routing.
- **R4-6 (minor).** File: DefaultLinkManager.kt:333-336.
  - What is wrong: the "gone" exit depends on an event order that no comment states.
  - Fix: document it, or exit on "gone" only after the link was present during the wait.
- **R4-7 (minor).** File: LinkReaderTest.kt.
  - What is wrong: the Closing exit is not tested.

### Verdict
Merge. R4-5 to R4-7 can follow later; none of them affects the D6 fix.
