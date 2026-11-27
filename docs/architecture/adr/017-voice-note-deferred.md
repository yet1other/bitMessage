# ADR-017: Voice note button visible, disabled in v1

Status: Decided by the developer ("Keep button, later") · 2026-11-27

## Context
The C3/C4 composer shows a mic ("Record voice note") that becomes Send when typing. The product has no
audio, and no audio library is in the fixed decisions.

## Decision
- v1 shows the mic disabled with the label "Not available yet"; typing still swaps it to Send.
- The wire format reserves media kind `audio` in FILE_OFFER (unknown kind → offer declined automatically).
- Voice notes come after the beta with their own ADR (recorder, codec, size rules over Bluetooth).

## Consequences
Design: the disabled mic state and its screen-reader label are not drawn yet.
