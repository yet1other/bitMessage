# ADR-030 amendment (draft): the initiator confirms the session and repeats message 3

Status: **Draft** (2026-12-04), for Ruslan's decision before the merge · changes "A message that does not open" and
"Handshakes over several hops" of [ADR-030](../architecture/adr/030-transport-nonces-multi-hop.md), and the session
reset and the result of a failed check in [ADR-029](../architecture/adr/029-identity-in-handshake.md)

## Context
ADR-030 says: "message 3 is not repeated: the responder restarts by the rule above". The initiator is Established
as soon as it wrote message 3. If that packet is lost, the initiator shows the peer as Nearby and seals messages
the responder cannot open. The recovery needs a direct, unreadable packet, so it cannot work over relays, and it
lets an unauthenticated packet end a handshake.

## Options
| Option | Pros | Cons |
|---|---|---|
| A. Message 3 is repeated until a transport packet of the responder opens (chosen) | works over any number of hops; a forged packet never ends a session or the handshake we started; Established means both sides have the keys | one more packet per handshake; the initiator is Established one round trip later |
| B. The hop ack (LINK_ACK) of message 3 confirms | no new packet | a hop ack is not sealed and covers one hop: anyone in range can forge it |
| C. Keep the restart rule | nothing to build | one hop only; a forged packet ends a handshake |

## Decision
A.

**Confirmation.** After it accepted message 3, the responder sends a NOISE_TRANSPORT packet with an **empty inner
payload** (length 0, padded to 256 B like any short message), sealed with the new keys. Any transport packet that
opens with the new keys confirms the session; the empty one is for a responder with nothing to send. The session
layer handles it: it never reaches `:core:messaging` and never sets a delivery status.

**Initiator.** After it wrote message 3 the session is *unconfirmed*:
- It keeps the bytes of message 3 and sends the same bytes again 1, 3, 7 and 15 s after the first time. Nothing is
  encrypted twice with one handshake nonce.
- The deadline is the one of the whole handshake: 20 s after message 1. Then the handshake fails and starts again
  after 5, 15, 60 s, also when it was a rekey.
- The unconfirmed keys only open packets. They never seal.
- First session with a peer: the peer is not in `established`, so it is not Nearby, `send` answers `NoSession`,
  and messages wait in the Outbox.
- Rekey: the initiator still seals with the old keys and the peer stays in `established`. The responder moves
  to the new keys on message 3 and keeps the old ones for 60 s, which covers the 20 s deadline.

**Responder, repeated message 3.** For 20 s after it accepted a message 3 it remembers those bytes. The same bytes
again mean the confirmation was lost: it sends a new confirmation (new nonce) and changes nothing else. Later, or
with other bytes, the packet is dropped and counted in `openFailures`.

**Forged message 3.** It is read on a copy of the handshake. One that does not decrypt changes nothing, so the
real one can still come. One that decrypts and fails the ADR-029 check ends only the pending answer it fits.

**Forged message 2.** It is read on a copy too. Message 1 is readable for everyone, so an attacker can answer it
correctly with their own keys; that message 2 decrypts and fails the ADR-029 check. Like a damaged one, it is dropped
and only counted (`identityBindFailures`). The initiator keeps waiting for the real one until its deadline.

**Link change.** The link to a peer can change without a moment with no link, for two reasons: a duplicate link
closed, or the peer restarted and this phone never saw the old link go (an iPhone as peripheral gets no disconnect
callback). An Established session stays. A handshake that we started and that is not confirmed is dropped, and a new
one starts at once on the new link: a peer that restarted does not know the old one, and the lower `PeerId` would
ignore that peer's message 1 until the deadline. If the peer did not restart, a late message 3 of the dropped
handshake can still complete on its side. So an accepted message 3 drops the older pending answers, and keeps the
newer ones: the new handshake then replaces that session.

**Link loss.** When the last link is gone, the session, our handshake and the pending answers are dropped, and the
next link starts a new handshake. That reset now happens only at the loss, not again when the next link is reported:
a message 1 that came just before the report would be thrown away.

**The restart rule (a, b, c) is removed.** Its premise is gone: an initiator seals nothing with keys that are not
confirmed, so an unreadable message no longer means that message 3 was lost. Kept as it was, it would collide
with a resend: one forged direct packet makes the responder forget the handshake, every repeated message 3 is then
unreadable, and the initiator (the lower `PeerId`) ignores the responder's message 1 until its deadline. **A
transport message that does not open never changes state, with no exception.** What recovers instead: the resend,
and the 5 s fallback, which a pending message 3 no longer blocks.

**A replayed message 1.** Message 1 is not authenticated, so anyone can send one. Before, it replaced the pending
handshake and the real message 3 could not be read. Now:
- a copy of a message 1 that is already pending is ignored;
- another message 1 gets its own pending handshake; the last 4 per peer are kept for 20 s each, and message 3
  completes the one it fits;
- answering a message 1 does not end the handshake we started, and does not stop our fallback or retry timer.

Limit: 4 new messages 1 between our message 2 and the real message 3 still push it out. The initiator then fails at
its deadline and starts again.

**One session on both sides.** With several handshakes at once, these rules keep both sides on the same keys:
1. The lower `PeerId` ignores message 1 of the other side from its own message 1 until its session is confirmed or
   failed (before: until message 2).
2. A valid message 2 drops the pending answers to the peer's own messages 1. For the lower `PeerId` this makes its
   handshake win. For the higher one it proves that the lower one has no handshake in progress.
3. An Established session drops every other handshake with that peer, except answers newer than the one that message 3
   completed. A completed answer is always removed: completing it twice would use its keys again from nonce 0.

## Wire change
No new packet type and no new field. A NOISE_TRANSPORT with inner length 0 gets a meaning. Both phones need the new
build: an older responder never sends the confirmation, so the initiator waits until that peer sends a message. No
`PROTOCOL_VERSION` change, because no build is released.

## Text for the architecture documents (the lead's files)
**04-state-machines.md §4.2**, the diagram lines
```
  Initiating --> Unconfirmed: msg 2 read, msg 3 sent
  Unconfirmed --> Unconfirmed: no answer, same msg 3 again after 1, 3, 7, 15 s
  Unconfirmed --> Established: first transport message of the responder opens
  Unconfirmed --> Failed: timeout 20 s after msg 1
  Responding --> Established: msg 3 read, confirmation sent
```
replace `Initiating --> Established` and `Responding --> Established`. In the UI table, the first row becomes "None,
Initiating, Unconfirmed, Responding". Below the diagram: "During a rekey the old session stays in use until the new
one is Established."

**05-wire-format.md §5.5**, row NOISE_TRANSPORT, add: "inner length 0 = session confirmation (ADR-030), handled by
the session layer".

In the text below the diagram, "and a new Ready link resets the peer's session to None" becomes "and the loss of the
last link resets it to None; a change to another link keeps an Established session and restarts a handshake in
progress". "A mismatch is `Failed`" becomes "a mismatch is dropped and counted".

**ADR-030**: "A message that does not open" becomes "It is dropped with no state change"; the bullet "message 3 is
not repeated" becomes a link to this decision. **ADR-029**, "When sessions start in M2": remove "if it receives a
NOISE_TRANSPORT it cannot open, or". "A new Ready link resets that peer's session to None, so a peer that restarted
always gets a new handshake" becomes "The loss of the last link resets that peer's session to None. If this phone never
saw the loss, a handshake in progress starts again on the new link, and an Established session is replaced by the
handshake of the peer that restarted (after at most 5 s)." "Any failure: the handshake fails" becomes "Any failure: the
message is dropped; for message 3 the pending answer ends too".

## Consequences
- One 256 B packet more per handshake.
- A packet is tried with all keys of the peer (current, unconfirmed, previous) before it counts as a replay. Before,
  the first key that had seen the nonce ended the search, and the confirmation of a rekey has nonce 0.
- If the higher `PeerId` restarts while the lower one waits for its confirmation, the new session starts as soon as the
  lower one gets the report of the new link. Until that report it ignores the other side's message 1.
- A duplicate link that closes during a handshake costs one more handshake. Messages that the responder sealed in
  between with the dropped keys are sent again by the delivery engine.
- `handshakeFailures` no longer counts a responder whose message 3 never came. The initiator counts the failure.
- If every confirmation of a rekey is lost, the responder already uses keys that the initiator drops at its deadline.
  The initiator starts again 5 s later. Messages of that time are sent again by the delivery engine.
- M3 adds the repeats of messages 1 and 2. The copy of a pending message 1 that is ignored today then gets the
  stored message 2.
