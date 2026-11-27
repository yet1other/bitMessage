# ADR-002: One state owner per module, pure reducers

Status: Accepted · 2026-11-27

## Context
The developer prefers a deterministic, state-based design: explicit state machines, no shared mutable maps,
all state changes through one place per module. BLE callbacks arrive on platform threads in any order.

## Options
| Option | Pros | Cons |
|---|---|---|
| A. Mutex-protected shared maps | familiar | races and lock ordering bugs; hard to replay |
| B. One owner coroutine per module + pure `Reducer(state, event) → (state, effects)` (chosen) | deterministic; replayable; virtual-time tests; no locks | effects need an interpreter; one more indirection |
| C. MVIKotlin stores below the UI | one pattern everywhere | stores are UI-lifecycle oriented (template uses them per component) |

## Decision
B. Each engine (`LinkManager`, `MeshRouter`, `SessionManager`, `DeliveryEngine`, `FileTransfer`,
`WipeService`) has one inbox (bounded), one coroutine on `limitedParallelism(1)`, immutable state published as
`StateFlow`. Time and randomness are inputs. MVIKotlin stays in features (template rule).

## Consequences
- Every transition in [04-state-machines.md](../04-state-machines.md) is a unit test.
- Callbacks only call `offer(event)`; a full inbox is a counted drop, never a block.

Source of the idea: the Elm architecture / functional core-imperative shell; no code taken.
