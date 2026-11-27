# ADR-019: Wire compatibility with bitchat

Status: **Decided** by the developer · 2026-11-27: own protocol (option C)

## Context
bitchat (<https://github.com/permissionlesstech/bitchat>) is an installed BLE mesh messenger. Its format, from
`WHITEPAPER.md` and `bitchat/Protocols/*.swift` (read 2026-11-27): binary header (version, type, TTL, timestamp,
flags) + 8-byte sender ID + optional 8-byte recipient + payload + optional Ed25519 signature; TTL 7; Noise
frames padded to 256/512/1024/2048; ~469-byte fragments; LRU seen-set by sender/timestamp/type/digest;
`Noise` payload types including private files `0x20`, verification `0x10`/`0x11`, Nostr carrier packets.
The format moves: files moved between folders, prerelease aliases are kept (`0x09` → `0x20`), new packet
families (board, voice burst, vouch, courier) keep arriving.

## Options
| Option | Pros | Cons |
|---|---|---|
| A. Fully compatible | talk to installed bitchat clients; larger mesh on day one | another project sets our format and its pace; we inherit its choices (persistent sender ID, Noise-only padding, Nostr types); our group, verification and Outbox semantics differ and would need translation; their changes can break our stability guarantees |
| B. Partly compatible (BLE framing only: same service, header, fragments) | relaying for each other's packets | no user-visible interop (different payloads); still bound to their header evolution; mixed meshes are hard to test |
| C. Own protocol, bitchat as a reference (recommended) | full control of determinism, sizes, versioning; one format to test | no interop with bitchat users |

## Decision
C. The goal of this phase is a stable mesh we can reason about end to end; compatibility couples that to an
external, fast-moving format. Keep the option open: our header is versioned, and a bridge (separate service
UUID, translation at the edge) could be added later without changing the core.
