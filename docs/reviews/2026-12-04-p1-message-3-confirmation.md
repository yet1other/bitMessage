# Review: P1, message 3 confirmation

Base `4108afb`, uncommitted changes of the protocol-engineer. Ownership check: exit 0, every file is in the area.
Reviewed by reading the diff and the layers around it, and by running tests in a scratch copy of P1 on top of
`3080b69`. No device was used. "Probe" = a test I added in the copy only.

**Verdict of the first review: merge after fixes** (final verdict: see Re-check). Three major findings, no blocker. Findings 1 and 2 each have a small fix that passed all
protocol and messaging host tests in the copy. Finding 3 needs tests only.
**Restart rule: accept the removal** (see below).

On `3080b69` + P1: crypto 7, protocol 32, messaging 42 tests pass on the host and on the iOS simulator.
`checkNoKotlinRandom` passes.

`SessionManager.kt` is in `core/protocol/src/commonMain/kotlin/com/yet1other/bit/protocol/`.

## Findings

### 1. Major: a link change during the handshake can block the new session for up to 30 s (5 s on the base)
`SessionManager.kt:158-162` (link change) with `:220` (the lower `PeerId` ignores message 1)

The lower `PeerId` now ignores message 1 until its session is confirmed. When the peer restarts or resets, and this
phone only sees link 1 become link 2, it repeats a message 3 that the peer no longer knows. It also ignores the peer's
message 1. This is a normal case for an iPhone as peripheral: it gets no disconnect callback, and `LinkReducer.hello`
replaces the dead link in one step, so the session layer never sees a gap.

Probe, lower `PeerId` unconfirmed, the other side resets, time from the new link to a message each way:

| Peer away for | Base | P1 | P1 with the fix below |
|---|---|---|---|
| 0 s (link change only) | 5 s | 25 s | 0 s |
| 5 s | 5 s | 20 s | 0 s |
| 12 s | 5 s | 13 s | 0 s |
| 26 s | 5 s | 30 s | 0 s |

The draft says "up to 25 s". The 26 s row is worse: the second attempt goes to the dead link and blocks again. From the
kill to the first delivered message that is about 56 s, against the M2 limit of 30 s.

Full stack on the simulated air, 600 runs per cell, runs that needed more than 10 s:

| Scenario | Base | P1 | P1 with the fix |
|---|---|---|---|
| peer killed in the first 1.5 s, peripheral not told, 8 ms writes | 25 | 48 | 1 |
| same, 60 ms writes | 68 | 145 | 22 |
| link drop in the first 1.5 s, peripheral not told, 60 ms writes | 273 | 338 | 167 |
| peer killed after 40 s (the K runs), peripheral not told | 3 | 6 | 0 |
| first contact, peripheral not told, 60 ms writes | 108 | 94 | 58 |

The K runs kill an old session, so they rarely hit this. A kill or a duplicate link during the handshake does.
The base already has many slow runs of the same kind, and the fix removes most of them.

Fix that I tried: when the link changes while our own handshake is pending, drop it and start a new one on the new link,
instead of `sendMessage3`. It also removes a side effect: each link change uses up one step of the repeat schedule.

Test that shows it: drop the confirmation, set the responder's links to empty and then to link 2, set the initiator's
links straight to link 2. A message each way must open within the 5 s fallback.

### 2. Major: a well-formed forged message 2 still ends the initiator's handshake; the draft says it does not
`SessionManager.kt:227`, `docs/drafts/adr-030-message-3-confirmation.md` ("Message 2 is read on a copy too: a forged one
no longer ends the initiator's handshake", and option A: "only an authenticated packet changes state")

Anyone who sees message 1 can build a message 2 with their own keys. It decrypts, fails the ADR-029 check, and
`failHandshake` ends our handshake. The real message 2 is then refused. Repeated, the backoff grows to 60 s.
The test `aForgedMessage2DoesNotEndTheHandshake` only uses damaged bytes. The area notes list this as open for M3, but
Ruslan decides on the draft, and the base behaves the same, so nothing improved for this attack.

Probe: forged message 2, then the real one. P1: no session, 5 s to recover. With
`?: return countFailure(identity = true)` in line 227: the real message 2 completes at once. Nothing is written before
the proof, so this is safe for nonces.

Test that shows it: a `NoiseXxHandshake` responder with other keys answers the initiator's message 1 before the real
responder.

### 3. Major: no test protects the line that prevents nonce reuse
`SessionManager.kt:310` (`session.responding.clear()` in `establish`)

This line alone stops one handshake from completing twice. The code is correct today. Without it, replayed messages 3
of two handshakes complete them again and again, each time with a new `TransportCipher` on the same keys and nonce 0.
All 32 protocol tests still pass without it. Probe with two pending handshakes and the replays A, B, A, B: 1 completed
handshake on P1, 5 without the line.

Also without a negative test (I removed each line, all tests passed):
- `:186` `reset` drops the pending answers. Without it, a message 3 from before the link loss sets up a session
  (ADR-029). A probe fails without the line and passes on P1.
- `:265` an expired answer does not accept message 3.
- `:270` a failed proof removes that answer.

### 4. Minor: the `TestMesh` change can hide real nonce reuse
`TestMesh.kt:156-162`

The engineer's explanation is right (see Claims). But the extra `open` clears the state that BouncyCastle compares, so
a real reuse right after it is not reported. Probe: seal, other open, same seal again: no error. Suggested: the test
helper records (key, nonce) of every seal and fails on a repeat with other data.

### 5. Minor: the draft does not amend every sentence it changes
ADR-029 "A new Ready link resets that peer's session to None, so a peer that restarted always gets a new handshake" and
`04-state-machines.md:71` say the old rule. The reset is now at the loss of the last link. The draft lists neither.

## The restart rule: accept the removal

| | Remove (P1) | Keep it next to the resend |
|---|---|---|
| Message 3 lost, initiator has a message to send | 1 s (next tries 3, 7, 15 s); the base needed one round trip | same as P1: the initiator seals nothing yet, so nothing triggers the rule |
| Message 3 lost, nobody sends | 1 s; the base needed the 20 s deadline | same |
| Message 3 lost once, one forged direct packet | **1 s** | **25 s** |
| Peer restarted | fallback 5 s, plus finding 1 | same: the rule never covered this, a restarted peer waits for no message 3 |

The resend does not strictly need the removal, but the rule has no legitimate trigger left. I kept the rule (a, b, c) in
a copy: it fired in 0 of 4 200 simulated runs (no packet loss in these runs), and it gives an attacker a 25 s delay for
one packet. The only recovery lost is up to 1 s when message 3 is lost and a message waits.
Rule (c) then needs no test in the tree. My own test of it passes on the base and fails without `rested`.

## The lead's questions

- **a.** Confirmed, see finding 1. Kill during the handshake: about 26 s from the kill if the peer is back before the
  retry, about 56 s if it comes back at 26 s. Kill of an old session: no clear difference to the base.
- **b.** Yes, an old session survives when a loss and a new link are one change. The base does the same (5 s fallback).
  P1 is worse only with a pending handshake (finding 1). The removed reset on first contact adds no case I could find:
  every loss that is seen clears the state.
- **c.** Rejected for the code: late messages 2 and 3 are refused after a reset (probe). The test is missing (finding 3).
  A late message 3 can still complete at a responder that did not reset, after the initiator gave up. It passes the
  ADR-029 check, and the initiator's next handshake replaces that session.
- **d.** Rejected. Message 3 is written once, on the copy, and the original is dropped. The original cannot write: it has
  not read message 2. The arrays are replaced, never changed. The `TransportCipher` of the unconfirmed session is the
  one used later, so its counter and window continue. 1 500 rounds of the random test: 579 156 seals, no (key, nonce)
  pair used for different data.
- **e.** Rejected. A timer that fires for an older handshake finds nothing to do, or the new handshake replaced it. The
  remaining race is a timeout already in the command queue when a new handshake starts; the base has it too.
- **f.** Nearby: the responder at message 3, the initiator one round trip later (0.1-0.2 s more in the simulation). While
  unconfirmed, messages stay Queued and go out when the session is Established. A rekey with lost confirmations loses
  nothing: the Outbox sends again after the 5 s hop-ack timeout or at the new session, and the receiver drops duplicates
  by message id. The delay is up to 25 s for the responder's messages. Any packet of the responder that arrives ends it.

## Claims

Checked from the lead's list; I did not see the engineer's report itself.

| Claim | Result |
|---|---|
| A forged message 2 does not end the initiator's handshake | **False** for a well-formed one (finding 2) |
| Recovery takes up to 25 s in the unseen restart | **Too low**: 30 s after the new link (finding 1) |
| Four mutations each made a test fail | **No evidence in the tree.** I ran 15 of my own: 11 failed a test, 4 did not (finding 3) |
| "cannot reuse nonce" was not real reuse | Confirmed: BouncyCastle compares with the last init, also of an `open`. One failed `open` and then the first `seal` with that key and nonce reproduces it. A phone never opens with its send key |
| Random test, 1 500 rounds | Confirmed |
| Delivered has one path | Confirmed: `markDelivered` has one caller, `Persist(Delivered)` one source, `Acked` one source |
| Test counts on host and iOS | Confirmed |
| All other claims in the list | Match the code and a test |

## Re-check

Second round of the same uncommitted changes, again on top of `3080b69`.

**Final verdict: merge after one test is added (finding 6). No new review is needed for it.** The code has no open
finding. Crypto 7, protocol 39 and messaging 42 tests pass on the host and on the iOS simulator. The random session test
passes with 1 500 rounds. The ownership check names only this review file, which is mine.

| Finding | Result |
|---|---|
| 1 link change | Fixed. Away for 0, 5, 12 and 26 s: recovery at once. Away for 21 s (our handshake has just failed): 4 s |
| 2 forged message 2 | Fixed. The real message 2 completes the same handshake |
| 3 missing tests | Fixed. Each of the four lines now has a test that fails without it |
| 4 nonce check in `FakeMesh` | Fixed. My own record of every (key, nonce) also found no reuse |
| 5 draft | Fixed |

### The new rule "an accepted message 3 keeps the newer answers"
`SessionManager.kt:276-279`

- **Completing twice: no.** The completed answer is never kept.
- **Replacing a working session: no.** In 600 random rounds I let a session work and then replayed every recorded
  handshake message twice, in random order. No session broke.
- **Different sessions on the two phones: no.** All 600 rounds recovered, in 25 s at most. The median is 0.9 s; with the
  code of the first review it was 12.6 s.
- **Flapping links:** a handshake does not finish while the link changes faster than one handshake takes (every 100 or
  150 ms, at 40 ms each way). From 200 ms on it finishes in the first gap. After the flapping the session works within
  1 s. A real link needs longer than that to come up, so this is not a finding.

### 6. Major, test only: no test protects "the older answers are dropped"
`SessionManager.kt:277` (`session.responding.drop(index + 1)`)

The code is correct. With the older answers kept too (`filter { it !== response }`), all 39 protocol tests pass, but a
late or replayed message 3 of an older handshake replaces the working session with keys that the initiator dropped. In
my 600 rounds that broke 8 sessions, and 3 more rounds had no working session after 120 s.

`replayedMessages3CompleteAHandshakeOnlyOnce` sends the older message 3 first, so it cannot see this. Test that shows it:
complete the newer handshake first, then inject the older message 3. The responder must still count 1 completed handshake,
and a message each way must open. My probe does this: it passes on P1 and fails with that change.

### Kill simulation
Peer killed in the first 1.5 s, peripheral not told, 600 runs, runs over 10 s:

| | Base | Base, second run | First P1 | P1 now |
|---|---|---|---|---|
| 8 ms writes | 25 | 28 | 48 | **1** |
| 60 ms writes | 68 | 71 | 145 | **24** |
| K runs (peer killed after 40 s), 8 ms writes | 3 | 7 | 6 | **0** |

All runs that are left over 10 s take about 31 s, and over 30 s the count went up (60 ms writes: base 3, now 24). I
traced the same pattern at first contact: the session is up in under 1 s and the message has arrived. Its DELIVERY_ACK
was written to a duplicate link that then closed. The session stays, so nothing sends the ack again until the sender's 30 s
timeout. Only "Delivered" is late. The base has the same fault (first contact, 60 ms writes, over 30 s: base 59, now 55).
In the kill runs the slow handshake used to hide it.

**Not part of P1; new task for `core:messaging`:** send the owed acks again when a link closes but the session stays.
