# ADR-013: Verification: rotating QR, check code, 1-hop rule, safety number

Status: Accepted (fixed decision) · 2026-11-27

## Context
Fixed: QR changes every 30 s with a one-time value; the confirmation is accepted only from a peer 1 hop away;
a short check code is computed on each phone from both identity keys and the one-time value and is never sent;
compare path: one 60-digit safety number (12 groups of 5).

## Design
| Item | Rule |
|---|---|
| QR payload | `ver(1) noiseKey(32) signingKey(32) V(16) issuedAt(4)` + Ed25519 signature (≈ 150 B, binary QR) |
| One-time value `V` | new every 30 s; the phone remembers the last 2 values (60 s) and marks each used once |
| Check code | `HMAC-SHA256(key = V, fpLow ‖ fpHigh)`, first 4 bytes, 8 hex in 2 groups ("A7F3 09C2"); fingerprints sorted |
| Confirm request | VERIFY_REQUEST{V} inside Noise |
| 1-hop rule | accept only if `ReceivedPacket.hops == 0` **and** the ingress link is bound to the sender: after a Noise session exists, each side sends LINK_BIND{linkNonce} on every direct link; a link is bound to peer P when P's session delivers the nonce of that link |
| Result | Codes match → both Verified (VERIFY_CONFIRM); Codes are different → both "Not verified" (VERIFY_REJECT) |
| Safety number | for each fingerprint: 30 digits from `SHA-512` iterated 5 200 times over `(version ‖ keys)` (Signal-style), 5-byte chunks mod 100 000; sorted by fingerprint, concatenated → 60 digits |
| Camera refused | "Compare safety number instead" |

## Options for the 1-hop proof
| Option | Pros | Cons |
|---|---|---|
| A. Trust `hops == 0` alone | trivial | any relay can rewrite the unsigned TTL byte |
| B. `hops == 0` + link bound by LINK_BIND inside Noise (chosen) | a remote attacker cannot pass a confirm off as local without relaying live | a real-time relay ("wormhole") is still possible |
| C. Distance bounding / RSSI threshold | stronger presence proof | not reliable on phones |

The check code is the real defence against a key substitution; the 1-hop rule adds a presence check.
Limitation recorded, not a blocker.

Idea sources: Signal safety numbers (numeric fingerprint), bitchat QR verification (reference only).
