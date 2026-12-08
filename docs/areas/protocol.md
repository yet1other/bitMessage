# protocol area notes

## Decisions
- 2026-12-04: Message 3 is repeated until a transport packet of the responder opens; the restart rule of ADR-030 is
  removed. Decided 2026-12-08: `docs/architecture/adr/030-amendment-message-3-confirmation.md`.
- Delivered: the only path is `Inbox.receive` → `DeliveryEvent.Acked` → `DeliveryReducer.acked` → `markDelivered`.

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

## Open items
- `SessionManager.sessions` gets an entry for every sender that a handshake packet names. Bound it in M3.
- When a duplicate link closes, one phone can see no Ready link for some ms. It resets its session, the other one keeps
  it, and messages wait up to 5 s for the fallback (simulation, also before this task).
