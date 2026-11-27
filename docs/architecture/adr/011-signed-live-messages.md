# ADR-011: Signed, not encrypted, live-area messages

Status: Accepted · 2026-11-27

## Context
The live area is public and not encrypted (product). The design shows a `#fingerprint` suffix that "tells
peers apart" and a verified icon that "shows trust" (C5). Without a signature anyone could post as anyone.

## Options
| Option | Pros | Cons |
|---|---|---|
| A. Unsigned plain broadcast | 64 B smaller | `#suffix` and verified icon are forgeable: the design's trust cues become lies |
| B. Ed25519 signature by the sender's identity key (chosen) | suffix and verified icon are real; relays drop forgeries | 64 B per message; verify per message (fast) |

## Decision
B. LIVE_MESSAGE is signed; relays verify before relaying (`bad_signature_drops`). Text only, ≤ 500 B, never in
the Outbox. Replay bounded by dedup and the 15-min timestamp window. History per the Live area setting.
