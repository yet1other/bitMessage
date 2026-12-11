# ADR-033: Announce rules: required fields, sequence, pinned keys, schedule, unknown signers

Status: **Decided** 2026-12-11 (developer). From the M3 1.2 review
([2026-12-11-m3-1.2-mesh-broadcast.md](../../reviews/2026-12-11-m3-1.2-mesh-broadcast.md), findings 2-4 and
recommendation B). Changes §5.2 and §5.5 ([05-wire-format.md](../05-wire-format.md)).

## Context
A LIVE_MESSAGE is verified with the signing key from its sender's ANNOUNCE (ADR-011). The 1.2 review found:
the mesh replaced a known peer's key on a new announce and verified live messages with its own copy, so the
handshake check of ADR-029 could not veto it (finding 2); throwaway identities could evict a real neighbour's
announce (finding 3); nobody sent announces, so one lost announce or a restart silently dropped a peer's live
messages (finding 4); announces without a nickname or sequence decoded to null, and an old announce could roll
a nickname back (recommendation B).

## Decision
1. **Required fields.** ANNOUNCE must carry nickname (1..32 B strict UTF-8) and announceSeq (4 B). Missing → malformed.
2. **Sequence.** `announceSeq = max(lastSent + 1, now in seconds since 2026-01-01 UTC)`, persisted before the
   announce is sent. It is strictly increasing across app restarts and clock changes. A receiver keeps the
   highest sequence per sender: higher → accept, equal → duplicate, lower → drop (`stale_announce_drops`).
3. **Pinned keys; the protocol side decides.** The mesh verifies the signature and that the keys name the sender
   (`PeerId` = first 8 B of the fingerprint), then asks the protocol side to accept the announce. The protocol
   side compares the signing key with the one bound in the handshake (ADR-029) when a session exists, and
   pins (noiseStaticKey, signingKey) to the `PeerId`. **A key change means a new peer:** a pinned `PeerId` never
   takes other keys; an announce with different keys for it is dropped (`bad_signature_drops`). Live messages
   are verified only with the pinned or cached key the protocol side accepted.
4. **Two caches.** Pinned neighbours (a Ready link or a session now) are kept apart from announces of other
   senders. The others live in a separate bounded cache (LRU, 256 senders); it can evict only its own entries,
   so throwaway identities cannot evict a pinned neighbour. A pinned entry is unpinned 24 h after the peer was
   last in range.
5. **Schedule.** Our ANNOUNCE goes on each new Ready link at once, and on every Ready link every
   `ANNOUNCE_INTERVAL` (one constant, 15 s, the "Normal, foreground" row of §8.6; the battery profiles of phase 3
   replace it with the §8.6 table in the same one place). The 16-node budget test of phase 3 uses the constant.
6. **Unknown signer.** A LIVE_MESSAGE from a sender with no accepted announce is held (5 s, at most 64 messages
   in all, 8 per sender) and an ANNOUNCE_REQUEST goes out on the link it came in on. When the announce is
   accepted the held messages are verified and delivered; at the timeout they are dropped and counted
   (`unknown_signer_drops`). A held message changes no state until it is verified.
7. **ANNOUNCE_REQUEST** is a new control frame (channel 0, code 0x06, field peerId(8)): "send the announce of
   this peer". A phone answers for its own `PeerId` with its current ANNOUNCE on that link, at most once per
   2 s per link. In phase 3 a relay may answer with a cached accepted announce of that peer.

## Consequences
- Tests: a restarted sender's next announce is accepted; equal and lower sequences dropped; a pinned peer
  cannot be re-keyed; 1 024 throwaway announces leave pinned neighbours in place; a live message before the
  announce is delivered after the request, or dropped and counted at the timeout.
- Owners: mesh (radio-engineer) for the codec, verification order, caches, hold and the control frame;
  protocol (protocol-engineer) for accepting and pinning against the handshake; messaging for the schedule and
  the persisted sequence.
