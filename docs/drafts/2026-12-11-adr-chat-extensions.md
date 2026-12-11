# ADR-0XX (draft): Replies, reactions, delete for everyone, typing and read receipts in private chats

Status: **Proposed** (draft for Ruslan and the lead, 2026-12-11). The lead gives it its number when it is merged:
032 and 033 are taken (packet signature label, announce rules) and 034 is reserved for the Wi-Fi Aware draft, so
**035 or later**. The lead moves it to `docs/architecture/adr/`, then updates 05-wire-format §5.5, 06-storage
§6.1 and 04-state-machines §4.3 from it. Extends the inner payloads of §5.5, the handshake payload of
[ADR-029](../architecture/adr/029-identity-in-handshake.md) and the Outbox of
[ADR-009](../architecture/adr/009-transactional-outbox.md). Branch `feat/chat-protocol-extensions`.

## Context
PR #2 and PR #4 put the Telegram-style chat UI in place (quote block, reaction chips, emoji picker, who-reacted
sheet, delete dialog, Read note). Most of it is Preview-only because the protocol carries none of it: §5.5 names
READ_RECEIPT (0x03) and REACTION (0x04, "emoji index 0-5") but neither is implemented; `replyTo` is on the wire
in PRIVATE_MESSAGE but not stored. The design canvas (C3b) wants any emoji, several per person.

Ruslan asked (2026-12-11) for replies, reactions, delete for everyone, typing and read receipts between phones,
with typing and read receipts designed to spend as little radio airtime as possible.

What makes this mesh different from a server chat:
- Every inner payload rides in a NOISE_TRANSPORT packet padded to **256 B at least** (ADR-029). On air a 3-byte
  "typing" signal costs the same 256 B as a short text. A standalone signal is never cheap; piggybacking is.
- There is no server to hold state or arbitrate: each phone keeps its own copy, updates arrive late, twice, or
  out of order, and the other phone may run an older build.
- "Delete for everyone" can only be a request to the other phone. A modified or older app can keep the message.

## Decision

### 1. Wire: inner payloads (first byte of the Noise plaintext, then TLV §5.4)

Inner codes are a separate number space from mesh packet types and link control frames, so they cannot collide
with the Live area work (packet types ANNOUNCE 0x01, LEAVE 0x02, LIVE_MESSAGE 0x03; control frame ANNOUNCE_REQUEST
0x06). The reservation in 05-wire-format (2026-12-11) lists inner codes 0x01-0x08 as assigned and 0x09-0x0F as free
for new private payloads. This ADR keeps 0x03 and 0x04 for the features §5.5 already assigned them to (read
receipts, reactions), replacing their never-implemented payloads, and takes 0x09 and 0x0A from the free range for
the two new ones. The lead confirms.

None of these payloads is signed with the identity key: they ride inside the Noise session, which already proves
who sent them (ADR-029). So the signature domain labels of ADR-032 do not apply to them.

| Code | Payload | TLVs | Delivery |
|---|---|---|---|
| 0x01 | PRIVATE_MESSAGE (existing) | + 0x05 replyTo(16) (already defined, now stored), + **0x06 readUpTo(16)** (new, optional) | Outbox, DELIVERY_ACK |
| 0x02 | DELIVERY_ACK (existing) | + **0x06 readUpTo(16)** (new, optional) | owed rows, hop ack |
| 0x03 | READ (replaces the unimplemented READ_RECEIPT) | 0x81 readUpTo(16) | owed row, hop ack, no end-to-end ack |
| 0x04 | REACTIONS (replaces the unimplemented REACTION index 0-5) | 0x81 eventId(16), 0x82 target(16), 0x83 version(8), 0x84 emoji list | Outbox, DELIVERY_ACK(eventId) |
| 0x09 | DELETE | 0x81 eventId(16), 0x82 targets(16 × 1..32) | Outbox, DELIVERY_ACK(eventId) |
| 0x0A | TYPING | 0x81 state(1): 1 typing, 0 stopped | fire and forget |

- **Emoji list (0x84):** `count(1)` then per emoji `length(1) UTF-8`; 0..8 emoji, each 1..32 bytes (one emoji
  with skin tone and ZWJ sequences fits). An empty list removes all your reactions on the target. The list is the
  **whole set** of the sender's reactions on that message, in the order they were added, never a delta.
- **version (0x83):** per reactor, strictly increasing: `max(now_ms, last_version + 1)`. The receiver keeps a set
  only if its version is higher than the stored one, so late, repeated and reordered updates converge.
- **eventId:** random 16 B, like a message id. It is what DELIVERY_ACK names, so reactions and deletes reuse the
  whole delivery machinery (Outbox, hop ack, window, retries, restart) without a second ack scheme.
- **readUpTo:** the message id of the newest message from the other side that the reader has seen in this chat.
- Every new field in an existing payload is optional (type < 0x80): an M2 build skips it.

### 2. Compatibility: capabilities in the handshake

ADR-029 reserved TLV 0x04 `capabilities` (≤ 64 B) in handshake messages 2 and 3; M2 builds read and ignore it.
It now carries a nested TLV: **0x01 chatFeatures(1)**, a bit mask: bit 0 reactions, bit 1 delete, bit 2 typing,
bit 3 read. Absent or unknown bits = not supported. It is inside Noise, so the rule "no capabilities in public
packets" holds. The session layer keeps each peer's mask in memory for the life of the session
(`SessionLayer.capabilities`); nothing is stored, because every new session announces it again. A build announces
a bit only once it handles that feature end to end (this branch: reactions).

A phone sends REACTIONS, DELETE, TYPING and READ only to a peer whose mask has the bit. To an older peer:
- reply works fully (replyTo is already in its decoder; it shows a plain message);
- reactions and deletes stay in the Outbox, Queued, without touching the air, and go when the peer's next
  session announces the bit (an older peer would drop them as malformed and never ack, so sending would only
  waste airtime every 30 s);
- read and typing are not sent at all;
- the delete dialog says the other phone's app cannot delete for everyone yet.

The lead decides whether the capability format should be the nested TLV above or wait for PEER_STATE (inner 0x05,
whose planned fields include capabilities).

### 3. Reply with quote
Stored as `message.reply_to`. The quote shows the original when it is on this phone; when it is not (deleted,
never arrived) the bubble has no quote block. Nothing is fetched from the other phone.

### 4. Reactions (any emoji, several per person)
- Limits: 8 emoji per person per message, 32 B each. The UI refuses a 9th.
- Sender: the new set is written to `reaction` + `reaction_set` and an Outbox entry (kind REACTIONS, payload
  stored) in one transaction (ADR-009). A chip is **pending** (50 %) until that entry is Delivered.
- Rapid toggles produce several entries; each is idempotent and versioned, so stale ones are harmless. When a
  newer set is written, the older entry for the same target is marked DONE in the same transaction if it is not
  acked yet, and the delivery engine drops it (one packet for the final set, not N).
- Receiver: honours a set only for a message in the chat with that peer; a set for a message it does not have
  yet is acked and dropped (no orphan rows). Duplicates are acked again.

### 5. Delete for everyone
- Only **your own** messages can be deleted for everyone; the receiver honours a target only when its sender is
  the requester. (Telegram also lets you delete the other side's messages; that is left out on purpose and is a
  decision for Ruslan, see Open questions.)
- Sender: deletes the rows and their reactions on this phone at once, cancels the Outbox entries of targets not
  yet delivered, and queues one DELETE (≤ 32 targets per packet).
- Receiver: deletes the rows and their reactions and keeps a **tombstone** (`deleted_message`), so a late
  retransmit of a deleted message is acked but not shown again. Tombstones live 96 h (the Outbox period max +
  24 h, as `received_id` in §6.4).
- The UI never promises more than the mesh can do. The dialog reads: "Also delete for Sam" (own messages only),
  and under it "Sam's phone deletes it when it gets this request. A changed or older app can keep it." Nothing is
  shown in the chat where a message was deleted by the other side (as in Telegram).

### 6. Read receipts (low airtime)
- Reading: a message counts as read when the chat is on screen with the app in the foreground. The reader keeps
  one owed row per peer: `pending_ack(kind = READ, message_id = watermark)`, replaced when it advances.
- **Piggyback first.** The watermark rides as TLV 0x06 on the next DELIVERY_ACK or PRIVATE_MESSAGE to that peer.
  Reading a message that just arrived while the chat is open therefore costs **zero** extra packets: the
  DELIVERY_ACK for it carries the read mark (an 18-byte TLV inside the same 256 B packet).
- **Coalesce otherwise.** If nothing goes to the peer within 2 s, one standalone READ goes. Opening a chat with
  50 unread messages costs one packet.
- Kept until the packet carrying it is hop-acked, sent again when the peer is reachable again, like owed
  DELIVERY_ACKs. No end-to-end ack: a lost read mark is repaired by the next one.
- Sender side: `readUpTo` X marks Read every own message in that chat with `sort_key ≤ X.sort_key` that is
  Delivered (a message whose DELIVERY_ACK is still on its way turns Read when it arrives). Read is the last
  status; `delivered_at` stays, `read_at` is set.
- Setting **Read receipts** (default on). Off: this phone sends none. It still shows the other side's.

### 7. Typing (low airtime)
- Sent only in a 1:1 chat on screen, to a peer reached over a **direct link** (hops = 0), with an Established
  session. Never queued, never retried, never relayed: the receiver drops a TYPING with hops > 0, so M3 relays
  never carry it.
- **Start**, not keystrokes: one TYPING(1) when the composer goes from empty to text; while the user keeps
  typing (a change in the last 5 s) it is refreshed **every 12 s**. At most one packet per 12 s per chat while
  typing (≈ 21 B/s), nothing while idle.
- **Stop** only when it matters: sending the message needs no stop (any message from the peer clears the
  indicator on the receiver); TYPING(0) goes only when the composer is cleared or the chat is left within the
  12 s window.
- Receiver: "typing…" in the chat header until TYPING(0), a message from the peer, the session ends, or 15 s
  after the last TYPING(1).
- Setting **Typing indicator** (default on). Off: this phone sends none.

### 8. Storage (schema 2 for replies, schema 3 for reactions; later features add their own migration)

| Change | Why |
|---|---|
| `message` + `reply_to BLOB`, `read_at INTEGER`; status adds `READ` | reply, read |
| `reaction(message_id, reactor, emoji, position)`, PK (message_id, reactor, emoji); reactor `X''` = this phone | multi-emoji, several per person |
| `reaction_set(message_id, reactor, version, event_id)`, PK (message_id, reactor) | last-writer-wins version; pending chip |
| `deleted_message(message_id PK, chat_id, deleted_at)` | tombstones for delete |
| `outbox` rebuilt without its reference to `message`, + `payload BLOB` (REACTION, DELETE entries carry their encoded inner payload; `message_id` holds the event id) | reuse the Outbox |
| `chat` + `peer_read_key INTEGER` | sort key of the peer's read watermark, so a later Delivered turns Read |

The M1→M2 schema changed in place (test phones were reset). These keep the phones' data: SQLDelight runs the
`.sqm` migrations on the next launch (`1.sqm` adds `reply_to`; `2.sqm` rebuilds `outbox` and adds the reaction
tables). Foreign keys were never switched on, but the outbox is rebuilt rather than keep a reference that event
entries would break.

### 9. Over hops (M3)
Replies, reactions, deletes and read marks are ordinary private payloads and travel over hops like texts. Typing
never does (rule 7). The 2 s read coalescing stays; the lead may raise it for hops > 1 once M3 routing exists.

## Airtime summary (one direct link, 256 B minimum packet)

| Action | Packets |
|---|---|
| Reply | the message itself (+16 B) |
| Read a message that arrives while the chat is open | 0 (inside the DELIVERY_ACK) |
| Open a chat with N unread | 1 |
| Typing for 1 minute | 5-6 (start + refresh every 12 s), 0 when idle |
| Add or change reactions | 1 per final set (+ DELIVERY_ACK back) |
| Delete up to 32 messages | 1 (+ DELIVERY_ACK back) |

## Options considered
| Topic | Chosen | Rejected and why |
|---|---|---|
| Reaction encoding | whole set per reactor with a version | add/remove deltas: order and loss bugs; the 0-5 index: the design wants any emoji |
| Reaction/delete reliability | Outbox + DELIVERY_ACK on an event id | a second ack scheme; best effort (a lost delete would silently keep a message) |
| Read receipts | watermark, piggybacked, coalesced | one receipt per message (N packets); none |
| Typing | start + 12 s refresh, direct link only | per keystroke (dozens of 256 B packets a minute); relayed (floods the mesh) |
| Compatibility | capability bits in the handshake | protocol version bump (forces both phones to update together); send and hope (old peers never ack, retries forever) |

## Consequences
- The quick six stay as the menu row; any emoji goes through the picker. `QuickReaction` loses its "protocol
  order" role (the index is not on the wire any more).
- The architecture docs (§5.5, §6.1, §4.3) and `13-ui-coverage.md` must be updated by the lead after acceptance.
- Device runs (validation-engineer): reply, reactions both ways, delete both ways incl. a retransmit after delete,
  typing start/stop/timeout, read while open and on opening, and an old build (M2 main) against this branch.

## Open questions for Ruslan and the lead
1. Inner codes 0x03, 0x04 (new payloads for the features they were assigned to), 0x09, 0x0A (from the free range),
   and the capability format (nested TLV in handshake 0x04, not PEER_STATE): confirm.
2. Delete the other side's messages for both, as Telegram does? Recommended: no (own messages only).
3. Read receipts reciprocal like Telegram (off = you don't see theirs either)? Recommended: no, simpler.
4. Edit is not in this ADR (Ruslan did not ask). It would be a seventh code reusing the eventId scheme.
5. A reaction to a message this phone does not have yet is acked and dropped (no orphan rows). With out-of-order
   delivery the peer's own message could arrive after its reaction to it, and that reaction is then lost.
   Recommended: accept it for now (rare on one hop); keep a short-lived orphan table if M3 relays show it.
