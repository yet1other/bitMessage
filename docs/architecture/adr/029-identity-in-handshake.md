# ADR-029: The signing key travels in the Noise handshake

Status: **Decided** by the developer (M2, 2026-12-01) · extends the handshake payload of
[ADR-004](004-noise-xx.md) · replaces the M1 peer rule of [ADR-027](027-m1-raw-mode.md)

## Context
ADR-018 derives the `PeerId` from the fingerprint, `SHA-256("bitmessage/fp/1" ‖ noiseStaticKey ‖ signingKey)`.
Noise XX gives each side the other's static key, but not the Ed25519 signing key, which M3 announces would
carry. M2 has no announces, so without more data a phone cannot check that a peer owns the `PeerId` it
claims in LINK_HELLO and in the mesh header.

## Options
| Option | Pros | Cons |
|---|---|---|
| A. Messages 2 and 3 carry the signing key and a signature over the handshake hash (chosen) | the `PeerId` is proven inside Noise in M2; announces in M3 stay as specified | 96 bytes more in two handshake messages |
| B. Pull a signed 1-hop ANNOUNCE forward into M2 | uses the M3 packet | announce rules (TTL, rate, suppression) in M2 |
| C. Trust the LINK_HELLO hint until M3 | nothing to build | any phone in range can claim any `PeerId` |

## Decision
A.

**Handshake payloads.** Message 1: empty. Messages 2 (responder) and 3 (initiator): TLV (§5.4):

| Type | Field | Size |
|---|---|---|
| 0x81 | protocolVersion | 1 |
| 0x82 | signingKey (Ed25519 public) | 32 |
| 0x83 | bindSignature | 64 |
| 0x04 | capabilities (PEER_STATE; empty in M2) | 0..n |

`bindSignature` = Ed25519(signingKey, `"bitmessage/bind/1"` ‖ h), where h is the handshake hash right before
the payload is encrypted (after the message's `s` and DH tokens). Both sides know that h, so the signature
binds the signing key to this handshake and to the static key in it.

**Check on the receiving side** (after the payload decrypts): verify `bindSignature` with h; compute the
fingerprint from the remote static key and `signingKey`; its first 8 bytes must equal the `sender` of the
handshake packet. Any failure: the message is dropped; for message 3 the pending answer ends too (amended 2026-12-08,
[ADR-030 amendment](030-amendment-message-3-confirmation.md)); nothing is stored, counter
`identity_bind_failures`.

**When sessions start in M2** (one hop, no announces): a session starts when a link to the peer reaches Ready.
The loss of the last link resets that peer's session to None. If this phone never saw the loss, a handshake in
progress starts again on the new link, and an Established session is replaced by the handshake of the peer that
restarted (after at most 5 s).
The lower `PeerId` initiates (ADR-004); the other side also initiates if no handshake started 5 s after the link became Ready. Concurrent initiation is solved by
the yield rule of §4.2. M3 moves to the lazy `ensure()` of §2.4 for peers beyond one hop.

**Peers and chats.** The `peer` row (with fingerprint, noise key and signing key) and its private chat are
created when a session is Established, no longer when a link is Ready (ADR-027). The Home row reads
"Peer 3F2A" (first 2 bytes of the `PeerId`) until nicknames arrive with announces in M3.

**Padding of NOISE_TRANSPORT** (§5.5 says 256/512/1 024, the layout was open): the plaintext is
`length(2) ‖ innerPayload ‖ zeros`. The zeros make the whole mesh packet 256, 512 or 1 024 bytes, the
smallest that fits; a payload that does not fit 1 024 bytes is not padded and is fragmented (§5.6). The
`PADDED` flag is set when zeros were added.

## Consequences
- The fingerprint and `PeerId` are proven in M2, before verification (M5) adds the human check.
- The identity of M2 = an X25519 static key pair and an Ed25519 signing key pair in `KeyVault`. The M1
  random `PeerId` is gone; test phones are reset (ADR-027).
- M3 announces carry the same keys; a phone that sees an announce whose keys differ from an Established
  session's drops the announce.
