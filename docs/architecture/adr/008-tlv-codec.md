# ADR-008: Manual TLV codec on kotlinx-io

Status: Accepted (fixed decision) · 2026-11-27

## Options
| Option | Pros | Cons |
|---|---|---|
| A. Manual TLV on kotlinx-io `Source`/`Sink` (chosen) | exact bytes; total decoders with size limits; no reflection | hand-written code per type |
| B. kotlinx-serialization CBOR / ProtoBuf | less code | less control over sizes and unknown fields; allocation on hostile input |
| C. Protocol Buffers (Wire) | schema evolution | new dependency, code generation |

## Decision
A. Rules: big-endian; LEB128 lengths; optional (< 0x80) vs critical (≥ 0x80) types; duplicates rejected;
every decoder checks the declared length against the remaining bytes and the per-type maximum before
reading. Golden vectors and fuzz tests per type ([10-testing.md](../10-testing.md)).
