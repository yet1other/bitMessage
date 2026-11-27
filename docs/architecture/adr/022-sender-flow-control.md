# ADR-022: Sender flow-control window

Status: **Decided** by the developer · 2026-11-27: option B as the start value

## Context
Two windows exist: (1) radio writes in flight per link, (2) file bytes sent but not yet credited by the
receiver. Android L2CAP `write()` returns before sending, so (2) must be app-level. Bandwidth-delay product at
30 kB/s pacing and ~300 ms app RTT ≈ 9 KB (estimate).

## Options for the Bulk window
| Option | Throughput | Memory / fairness | Notes |
|---|---|---|---|
| A. Stop-and-wait (1 chunk) | ≤ 50 % of the link | best | simplest |
| B. Fixed 16 KiB credit (4 GATT chunks or 1 L2CAP chunk), receiver grants with LINK_CREDIT (recommended) | near the paced rate | bounded per link; slow peer cannot hold more than 16 KiB of our buffers | tune 8-64 KiB on devices |
| C. Adaptive (AIMD on credit RTT) | best on good links | complex; oscillates on BLE | later, if B measures low |

Radio window: 1 outstanding write-with-response, or wait for `WriteReady` / `canSendWriteWithoutResponse` for
write-without-response (Blue Falcon `writeWithoutResponseReadiness`, `notificationReadiness` capabilities).

## Decision
B. The window is one named constant, `BULK_CREDIT_WINDOW_BYTES = 16 * 1024` in `:core:transport`, with a
comment naming this ADR. The device matrix in M7 measures 8, 16, 32 and 64 KiB on A-i and A-A pairs; the
constant changes only with those measurements recorded here.
