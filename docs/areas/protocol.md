# protocol area notes

## Decisions
- 2026-12-04: Message 3 is repeated until a transport packet of the responder opens; the restart rule of ADR-030 is
  removed. Decided 2026-12-08: `docs/architecture/adr/030-amendment-message-3-confirmation.md`.
- Delivered: the only path is `Inbox.receive` → `DeliveryEvent.Acked` → `DeliveryReducer.acked` → `markDelivered`.
- 2026-12-08 (P2): owed acks go out again on two triggers: a new session (`peerReachable`) and a Ready link gone
  that carried a DELIVERY_ACK without a hop ack (all owed acks of that peer from `pending_ack`). The row is still
  deleted only on the hop ack (ADR-028). No transport or mesh change needed: `SessionSendResult.Sent.link` says where
  each ack went. After review: `Inbox.linksChanged()` on every emission of `links` compares the in-flight entries with
  the whole Ready set (`readyLinks()`, the value the mesh picks from); a `Sent` on a link no longer Ready resends at
  once; each recorded ack is checked again after 5 s, because `links` is conflated. This also bounds `acksInFlight`.
- 2026-12-08 (P2): an ack refused by the session layer is counted per reason (`InboxCounters.acksNotSentBackpressure`,
  `acksNotSentNoRoute`, `acksNotSentNoSession`) and not retried before M3. NoRoute and NoSession follow every ordinary
  loss of the last link, so only Backpressure is a signal on its own in a device run (re-review finding 7).
- 2026-12-08 (P2): `SimNode` derives the identity keys from the seed (test code). A sim seed now reproduces a run.
- 2026-12-08 (P2): the Timeline is kept in time order (insert after every entry of the same or an earlier time).
  Link steps come from `LinkManager.linkUps` with their own `atMs`: `<atMs>:<Phase>/<role>/L<link id>`;
  LinkUpPhase.Ready is `LinkReady` (the old `LinkUp` is the link entering the Ready set and stays).

## Pitfalls
- A failed Noise read ends the handshake object. Read a message that may be forged on `NoiseXxHandshake.copy()`.
- `TransportCipher.open` checks the nonce before the tag: `Replay` from one session says nothing about the others.
- Message 1 proves nothing. It must not end, replace or delay a handshake or a timer. A message 2 that decrypts proves
  nothing either before the ADR-029 check: anyone can answer a message 1.
- A link can change with no report of a loss, and the peer may have restarted (iPhone as peripheral). Never continue
  an unconfirmed handshake on the new link.
- Remove a pending answer when its message 3 completes it. Completing it twice repeats the keys from nonce 0.
- The two sides can end on different sessions when both initiate. Run
  `SessionConfirmationTest.bothSidesAlwaysEndOnOneSession` with more `ROUNDS` after a change to the handshake rules.
- "cannot reuse nonce" from BouncyCastle in a test with two peers in one process is not nonce reuse: the JVM provider
  shares one cipher, and one peer tried to open with that key and nonce just before the other sealed with it. Real reuse
  fails the test with "a key and nonce sealed twice" (`FakeMesh.checkNonce`).
- `FakeMesh.drop` on both sides also loses the packets of `assertWorks`.
- First contact makes two links (both phones connect as central); one closes as a duplicate while the session
  stays. Anything written to it and not hop-acked is lost with no session event. With 60 ms writes this hit the
  DELIVERY_ACK in 183-228 of each 600 seeds (seeds 1-1800, Delivered at ~31 s); in ~16 % of runs it also left the
  `pending_ack` row after Delivered (only the LINK_ACK was lost). `FirstContactAckTest` guards it.
- A `session.send` suspends for the session owner: a link drop handled meanwhile finds nothing in flight. Check the
  returned link against the Ready set right after it, with no suspension before the entry is recorded. Link ids are
  a counter and never return.
- `LinkManager.links` is a conflated StateFlow: {} → {L1} → {} can reach a collector as nothing. Never rely on the
  difference of two samples alone to see every link loss.
- Identity keys from `vault.createIdentity()` are random on every run even with a fixed sim seed. The PeerIds decide
  the duplicate link and who initiates, so a seeded sim with random keys is flaky. Use `SimNode`'s seeded keys.
- A fake session layer in a test must refuse a link that is not Ready (as the mesh does), or the Inbox's resend on a
  gone link loops (seen as an OutOfMemoryError).
- `linkUps` replays its last 64: collect it with the `atMs` of the event, never the time of collection.

## Open items
- `SessionManager.sessions` gets an entry for every sender that a handshake packet names. Bound it in M3.
- When a duplicate link closes, one phone can see no Ready link for some ms. It resets its session, the other one keeps
  it, and messages wait up to 5 s for the fallback (simulation, also before this task). Reproduced with fixed keys:
  `TwoNodeSimTest.aDuplicateLinkClosedBeforeItsReplacementIsReadyKeepsTheSession` (seed 11, `@Ignore`d; about 18 of
  60 seeds on a reconnect). The link manager closes the losing duplicate while the winner is GattReady, not Ready.
