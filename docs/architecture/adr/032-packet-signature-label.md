# ADR-032: A fixed label on every packet signature

Status: **Decided** 2026-12-11 (developer). Proposed in the M3 1.2 review
([2026-12-11-m3-1.2-mesh-broadcast.md](../../reviews/2026-12-11-m3-1.2-mesh-broadcast.md), recommendation A).
Changes §5.3 ([05-wire-format.md](../05-wire-format.md)).

## Context
Signed packets (ANNOUNCE, LEAVE, LIVE_MESSAGE, GROUP_MESSAGE, GROUP_ACK) are signed with the identity Ed25519
key over the packet bytes. Every other use of the identity material already starts with its own label:
`bitmessage/fp/1` (fingerprint), `bitmessage/bind/1` (ADR-029), `bitmessage/noise/1`. The packet signature had
none. Nothing collides today (packet bytes start with version 0x01, bind with "b"), but every future signature
with this key would have to prove forever that its bytes cannot look like a packet. Nothing is deployed yet, so
the change costs one golden vector now and a version change later.

## Options
| Option | Pros | Cons |
|---|---|---|
| A. No label (as in 1.2) | none to change | each new signature must prove it never starts with `0x01 <type>` |
| B. Label `bitmessage/pkt/1` before the packet bytes (chosen) | domain-separated like every other use; 0 bytes on the air | one golden vector; a wire rule |

## Decision
B. The signed message is `"bitmessage/pkt/1"` (16 ASCII bytes, not sent) followed by every packet byte before
the signature except `ttl`, with the SIGNED flag set. Rule for the whole project: **every Ed25519 signature with
the identity key starts with its own label `bitmessage/<name>/<n>`.** The `PacketSigner` signs only messages
that start with `bitmessage/pkt/1`, so it cannot be used to sign anything else.

## Consequences
- §5.3: the signature row names the label. A receiver that verifies without the label rejects every packet:
  the change is made before the first deployed build.
- `hops` and the initial TTL stay outside the signature (relays change them): `hops` is never a security signal.
