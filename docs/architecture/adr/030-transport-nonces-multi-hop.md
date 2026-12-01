# ADR-030: Noise transport over multi-hop paths: explicit nonce, sliding replay window

Status: **Proposed** (2026-12-01, written before M3; the developer decides) · makes the transport part of
[ADR-004](004-noise-xx.md) precise for relayed paths

## Context
From M3 a private message may travel over several hops and several links, and a relay floods it (ADR-020).
On that path packets are lost, duplicated (two relays, a retransmit) and reordered (two routes, a slower hop).
Noise's default transport uses implicit nonces: each side counts messages, and the receiver must see them in
order and without gaps. That only works over one reliable, ordered channel, such as a single L2CAP link. One lost
or reordered packet on a mesh path would desynchronize the counter and break the session until a new handshake.
The M2 code already carries an explicit nonce (`TransportCipher`, §5.5); this ADR fixes its rules before relays
exist.

## Options
| Option | Pros | Cons |
|---|---|---|
| A. Explicit 8-byte nonce in every NOISE_TRANSPORT packet, sliding replay window of 1 024 per session (chosen) | survives loss, duplicates and reorder; one session per peer, independent of links and routes | 8 bytes per packet; a packet older than the window is refused |
| B. Implicit nonces, one session per link | standard Noise; no window | breaks on the first loss on a multi-hop path; a relayed message has no single link |
| C. Implicit nonces plus resynchronization | small packets | a resync protocol of our own; still fails under reorder |
| D. A fresh handshake per message | no nonce state | 3 extra packets per message on a slow mesh |

## Decision
A.

**On the wire.** NOISE_TRANSPORT payload = `nonce(8, big-endian) ‖ ciphertext ‖ tag(16)`. The ChaCha20-Poly1305
nonce is the Noise encoding of the same counter (32 zero bits, then 64-bit little-endian). Associated data is
empty, as in Noise transport messages. The mesh header (sender, recipient, TTL) is not authenticated by the AEAD;
a forged sender fails anyway because the receiver opens with the session of the claimed sender.

**Sender.** One counter per session and direction, starting at 0, +1 per sealed message, never reused: the
session lives in memory only (ADR-004), so a restart means a new handshake with new keys. A retransmission is
a new seal with a new nonce (and a new `packetId`); the `messageId` inside stays the same.

**Receiver.** One window per session: the highest nonce opened so far and a 1 024-bit map below it.
| Packet | Result |
|---|---|
| nonce above the highest | open; on success it becomes the highest, the window slides |
| inside the window, not seen | open (late or reordered) |
| inside the window, seen | `Replay`: dropped, counter `replays`; nothing else happens |
| older than highest − 1 023 | `Replay` (too old): dropped |
| tag does not verify | `Invalid`: dropped; the nonce is not marked, so a forged copy cannot block the real one |

A nonce is marked only after the tag verified. A lost packet is a gap that stays open while the window covers
it. A packet dropped as too old is a loss for the app: the Outbox sends the message again with a new nonce, and
the receiver's `messageId` dedup keeps it exactly once (ADR-009).

**Sessions.** One session per peer, not per link: any link or route may carry its packets, and a link change
does not touch it (since M2 only a peer with no Ready link starts over; M3 replaces that with the peer
directory). Rekey after 2^20 messages or 24 h; the previous receive keys are kept for 60 s for packets already
on the way (§4.2).

**A message that does not open.** It is dropped with no state change, with one exception: a new handshake
starts only when all of these hold: (a) we are the responder of a handshake and still wait for message 3 (the
initiator is done once it wrote message 3, so a transport message from it means message 3 was lost); (b) the
packet came directly from that peer (hops = 0) on the link our session with it uses; (c) no such restart for this
peer in the last 5 s. A relayed packet that does not open never changes state: anyone on the path could send one.

**Handshakes over several hops.** Each message of the handshake is a directed packet like any other and may be
lost:
- the initiator sends message 1 again after 3 s, 6 s and 12 s while message 2 has not come (same ephemeral key,
  so a late message 2 still matches);
- the responder answers a repeated message 1 of the same handshake (same ephemeral key) with its stored message
  2 instead of a new handshake;
- message 3 is not repeated: the responder restarts by the rule above;
- the whole attempt has a deadline of 20 s (§4.2), after which it fails and backs off 5, 15, 60 s;
- an established session stays in use until a new handshake finishes and passes the ADR-029 check; a message 1
  (also a replayed one) never replaces it.

**Window size.** 1 024 covers the reorder depth of a 7-hop mesh at the M3 rates (a few messages per second per
peer); the device runs of M3 check it with counter `replays` (too old).

## Consequences
- Nothing to change in the M2 wire format; the window and the rules are in `TransportCipher` and its tests (loss,
  reorder, duplicate, forged copy).
- An L2CAP link (M7) still carries the same explicit-nonce packets: one format on every bearer.
- CipherState is never stored: no nonce can repeat after a crash.
