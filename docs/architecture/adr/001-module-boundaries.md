# ADR-001: Module boundaries

Status: Accepted · 2026-11-27

## Context
The task requires transport, routing, protocol/crypto, storage, media and UI to stay separate, on the
template's layout (`feature → core:domain ← implementation`, internal implementations, one bindings container
per module).

## Options
| Option | Pros | Cons |
|---|---|---|
| A. One `:core:mesh` module with everything below the UI | few modules | no enforced boundary; transport bugs leak into protocol code; slow builds |
| B. Layered modules: transport, mesh, crypto, vault, protocol, messaging, media, wipe (chosen) | each layer testable alone; the compiler enforces boundaries; matches the simulated-mesh seams | more Gradle modules |
| C. One module per packet type / feature | very fine grained | YAGNI, circular-dependency risk |

## Decision
B, as drawn in [01-module-graph.md](../01-module-graph.md). Modules are created in the milestone that needs them.
`:core:protocol` never touches the database; `:core:messaging` owns persistence of delivery state.

## Consequences
- The simulated mesh can replace exactly one layer (`BleRadio`) and run everything else for real.
- `:core:data` implements domain repositories by composing `:core:messaging` and `:core:database`.
