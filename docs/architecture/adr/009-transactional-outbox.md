# ADR-009: Transactional Outbox, idempotent message IDs

Status: Accepted · 2026-11-27

## Context
No message may be lost or sent twice after a process kill at any point. Radios cannot give exactly-once.

## Options
| Option | Pros | Cons |
|---|---|---|
| A. Commit first, send after; at-least-once on the radio; receiver dedup by `messageId`; ack after commit (chosen) | exactly-once effect in the UI; simple recovery: replay PENDING entries | a duplicate on the air sometimes |
| B. In-memory queue, persist on success | fast | loses messages on kill |
| C. Store-and-forward on relays (couriers, as bitchat) | delivery while the sender is away | not in scope: sender-side Outbox only (fixed decision); couriers carry text only in groups |

## Decision
A. Message row + Outbox entry in one transaction; `packetId` new per attempt, `messageId` stable for ever;
receiver inserts message + `pending_ack` in one transaction and acks after commit; duplicates are re-acked.
Kill-point table: [08-stability.md §8.3](../08-stability.md#83-crash-safety).

Idea source: the "transactional outbox" pattern from service architectures; bitchat's resend-until-ack
outbox (WHITEPAPER §5) as a reference. No code taken.
