# ADR-031: link liveness (reopen confirmation and HELLO-free silence)

Status: **Decided** 2026-12-09 (developer): B1 + B2 in M2; C deferred to M3, measured first. Drafted by the
radio-engineer (2026-12-08) after device run V2 D6. Changes §4.1 ([04-state-machines.md](../04-state-machines.md)),
§5.2 ([05-wire-format.md](../05-wire-format.md)) and §8.1 ([08-stability.md](../08-stability.md)).

## Context

### The V2 D6 run (build 9fc76c1, iPhone sending, Pixel as GATT peripheral)
The Pixel dropped the link (`drop a`). The burst then needed **105.7 s** to recover (Pixel Session +105.7 s;
`send→ack` p95 105.6 s). The M2 limit is 30 s. Files: `build/device-test/runs/V2D6/`.

What the logs show:
- **The connection never closed.** The Pixel called `BluetoothGattServer.cancelConnection` 16 times: once at the
  drop (20:12:16.447) and 15 times after "LinkManager: disconnect (link state machine)". There was no
  `onConnectionState` for that device for 100.5 s, until `connected=false` at 20:13:56.93.
  - Every connection callback also appears in pid 17941, Google Play services, which runs its own GATT server on
    the same link. Android's `cancelConnection` only releases our app's hold.
  - Blue Falcon 3.8.1 answers `DisconnectResult.Disconnected` as soon as it has called `cancelConnection`, and
    keeps the session Active until Android's callback.
  - In D5 the same drop closed after about 7 s (recovery 14.4 s), so this is not deterministic.
- **Data kept flowing both ways.**
  - Each iPhone write re-opened a Pixel link: `GattReady/Peripheral` L7-L21, 15 links, none Ready.
  - Each Pixel LINK_HELLO reached the iPhone: 14 iPhone reopens L21-L34 (`LinkReady/Central` + `LinkDown` +
    `LinkUp` in the same millisecond). Lined up by a constant clock difference of 10.70-10.76 s, each iPhone
    reopen came within tens of ms of the Pixel's link opening.
- **Why the Pixel never got Ready** (fixed in R4): the Pixel's `LinkReader` held the iPhone's first mesh frame for
  up to 5 s, waiting for Ready. The iPhone's LINK_HELLO queued behind it, and our 5 s hello timeout ended each link
  first.
- **Why the iPhone kept "Ready" links for 84 s:**
  - *Reopen without confirmation.* On a new LINK_HELLO on a Ready link, `LinkReducer.reopened` (`:346-356`)
    opens a new link and makes it Ready at once through `hello()`: it cancels `HelloTimeout` (`:309`) and starts
    none. The iPhone never learned that the Pixel had not taken its HELLO.
  - *The 45 s silence window never ran out.* `LinkReader` restarts it on every inbound segment
    (`DefaultLinkManager.kt:297`). The Pixel's LINK_HELLOs came every 5.1-11.1 s. One reader lived across all
    the reopens, because reopens do not end the radio connection.
  - *Hop-ack timeouts only resend.* `DeliveryReducer` (`:272-277`) requeues on timeout (5, 10, 20 s), and
    `linkDropped` (`:233-245`) requeues on every reopen. Neither ever closes a link: iPhone `hopAckTimeouts` 24,
    `requeuedOnLinkDrop` +225. This is by design (ADR-028).
- **How it ended:** the iPhone dropped its link L34 at its 557566 (cause not in the captured logs). Its next
  connect timed out, the link finally closed, and a new link was Ready 2-3 s later.

### Why the reader fix is not enough on its own
The R4 reader fix removes this trigger. With it, D6 recovers over the held connection in about 1 s (fake model:
under 2 s). But the run exposed that **nothing in the link layer ends a link whose peer does not take our
frames**:
- The reopen side trusts that its HELLO arrived.
- A peer that sends only LINK_HELLOs keeps the silence window open for ever.
- Delivery resends without end.

The next bug on either side that stops one link layer from reaching Ready would again cost about 100 s, or until
the radio happens to drop the link. Recovery should not depend on Android's `cancelConnection` taking effect
either.

## Options

| Option | What it does | Pros | Cons |
|---|---|---|---|
| **B1. Confirmed reopen** | A link reopened by the neighbor's new LINK_HELLO stays in Hello, and the existing 5 s `HelloTimeout` runs, until the neighbor's first frame other than LINK_HELLO. Every link sends one LINK_KEEPALIVE when it becomes Ready, so that frame comes within one round trip. | No new frame, no new timer. It closes the exact D6 hole in about 5 s, on the side that can disconnect (the central). It makes "LINK_HELLO exchanged" true on the reopen path. | It changes the reopen edge and the KEEPALIVE sending rule (a wire-behaviour change). One round trip more before a reopened link is Ready. An older peer never sends the KEEPALIVE (see Compatibility). |
| **B2. HELLO-free silence** | LINK_HELLO frames no longer reset the 45 s silence window. Every other frame does: Mesh, Bulk, Ack, KeepAlive, Close, Credit. | Purely local; no wire change. A reconnect loop can no longer keep a dead link "alive". A Ready peer sends a non-HELLO frame at least every 20 s (keepalive), so a healthy link cannot trip it. | Slow: 45 s. On its own, D6 would have recovered in about 50 s, still over the limit. |
| **C. Owed-traffic check** | Keyed by radio ref, not by link. Once we write a Mesh frame, if no Ready-only frame (Mesh, Ack, KeepAlive) arrives within N ≈ 5-6 s, close as on silence. | Also catches a peer that is Ready and sends keepalives but no longer consumes our frames, which B1 and B2 miss. | A new timer and a new trigger. Risk of false closes under bursts: at 7-11 kB/s a full 64-frame queue takes over 10 s to drain, and hop acks lag behind the peer's inbound queue. N would have to be measured first. It must not be per link (D6's links lived about 6 s each). |

## Decision (2026-12-09)

**B1 + B2 go into M2.** C is not built in M2; it is measured first (item 3). With them, in M2:

1. **Reproducible D6.** A debug-only toggle forces the D6 case on the Android peripheral: it ignores the
   neighbor's LINK_HELLO on a reopen (or runs without the R4 reader fix), so the neighbor's reopen side must
   recover through B1 by itself. The rerun includes at least 3 forced D6 runs with the Pixel as peripheral; a
   natural D run that does not hit the case does not count as a test of B1.
2. **The peripheral side does not depend on the radio closing.** When B1's 5 s wait times out on a peripheral,
   Android's hang-up may do nothing (V2 D6: `cancelConnection` held by a second GATT server for 100 s). The link is
   marked dead locally and takes no more frames, whether or not the radio reports a disconnect; a later frame from
   that connection goes through the normal open path. A fake end-to-end test covers the inverted roles (a stuck
   Android central, an iPhone peripheral that reopens) and names the timeout that recovers it.
3. **Instrumentation for C.** A per-link counter of hop-ack timeouts with no hop ack received on that link, in the
   stats. No closing logic. The M2 reruns give the data to choose N for C in M3.
4. **From the R4 review:** tests for the "Closing" exit of the reader's wait and for a burst behind a reopening
   LINK_HELLO; the radio-event ordering the reader relies on (`PeripheralReady` before that session's segments;
   the owner and the reader on one serial dispatcher) is written down in §8.1.

5. **Reopen damping (R5-6, added 2026-12-09 after review).** Under traffic, one extra new-nonce LINK_HELLO made the
   two sides reopen each other without end (each answer is a new nonce for the neighbor, and in-flight frames prove
   each reopen within one round trip; the loop predates this ADR). Rule: after a reopen on a radio ref (a new nonce on
   a Ready link, or on a reopened link still waiting for proof), a further reopening LINK_HELLO (a new nonce on a Ready link or on one still waiting for proof) on the same ref within
   `REOPEN_QUIET_MS` = 2 s does not reopen again; it ends the link as its hello timeout does (central: hang up, back
   off, fresh connection; peripheral: hang up, session dead here). Each reopen opens or restarts the window; only its
   timer, Stop or adapter-off clear it. No frame change. Genuine reopens in V2 D6 came 5-11 s apart. Limit: a loop
   whose round trip exceeds 2 s is not damped; the device reruns record real reopen spacing to check the window. Known cost (R5-7): an iOS peripheral is not told the central left, so the central's fresh LINK_HELLO can fall in
   the peripheral's open window and be damped once; recovery then takes 6-7 s instead of about 1 s. Accepted for M2;
   shorten the window to about 1 s if the reruns show real reopens are always further apart. A
   cause-level fix (telling frames sent before the neighbor saw our new HELLO apart) would need a frame change and a
   new ADR.

## Recommendation
**B1 + B2 for M2.**
- B1 closes the D6 hole in about 5 s plus a reconnect, so roughly 9-10 s even without the reader fix. It adds no
  frame and no timer.
- B2 is a cheap backstop for any loop of HELLOs. It removes the one input that kept a dead link looking alive.

Does B1 make C unnecessary?
- **For M2:** yes. M2's observed failure is a peer that never takes our HELLO (D6), and B1 covers it.
- **For M3:** not entirely. A peer that is Ready, sends keepalives, but stops consuming our mesh frames (a stuck
  reader or queue, a relay overload) passes B1 and B2. Hop acks then resend without end.
- I would defer C to M3, and first add a per-link counter of hop-ack timeouts without any ack received, to measure
  how often that case happens and how long healthy acks lag under bursts. Only then pick N.

### Design notes for B1
- **Reducer.** `reopened` keeps the fresh link in Hello with the neighbor's HELLO recorded (neighbor, nonce),
  starts `HelloTimeout(5 s)` and does not run `hello()` to Ready. It applies the duplicate rule when it goes Ready.
  - The first frame from the neighbor other than LINK_HELLO (Control KeepAlive, Ack, Close, Credit, or Mesh/Bulk)
    takes it to Ready.
  - The timeout gives `lost` + Disconnect, as any hello timeout.
  - A further new HELLO in that phase replaces the recorded one.
- **Reader.** A Mesh frame held for Ready is the proof itself. So the reader first reports "peer frame seen" for
  the ref (an internal `LinkEvent`, not on the wire), then waits. Otherwise it would hold the frame that Ready
  waits for.
- **Writer.** On Ready, in the normal path and the reopen path, the link queues one LINK_KEEPALIVE on Control.
  The writer sends Control before Mesh, so it arrives before the first mesh frame.
- **No deadlock.** The side whose link went through the normal Hello path never waits for proof, so two sides
  cannot wait for each other.
- **Cost for a healthy reopen:** about one round trip (50-200 ms) before the reopen side can send mesh frames or
  hop acks.

### Design notes for B2
- `LinkReader` keeps a `lastLive` time and waits against the deadline `lastLive + 45 s`, instead of restarting
  the wait per segment.
- `lastLive` moves on every segment of a frame that is not a LINK_HELLO. The class comes from the first segment:
  its channel is byte 1 and a Control frame's code is byte 4 (0x01 = LINK_HELLO). Continuation segments take their
  frame's class, so a long mesh frame keeps the link alive while it arrives.
- When the deadline passes: `Silent`, then a new window from now, as today. `silent()` still acts only on a Ready
  link (`LinkReducer.kt:362-366`).

## Doc changes (quoted, before → after)

### 04-state-machines.md §4.1
- Line 20, before:
  `Hello --> Backoff: no hello in 5 s / bad version`
  after:
  `Hello --> Backoff: no hello in 5 s (reopened: no other frame from the neighbor in 5 s) / bad version`
- Line 26, before:
  `Ready --> Backoff: supervision timeout / disconnect`
  after:
  `Ready --> Backoff: supervision timeout / disconnect / 45 s without a frame other than LINK_HELLO`
- New edge, after line 26:
  `Ready --> Hello: the neighbor's LINK_HELLO with a new nonce (it reopened over the same connection): new link, Ready on its next other frame`
- New note, after **Reconnect** (lines 38-39):
  > - **Reopen**: a LINK_HELLO with a new nonce on a Ready link means the neighbor opened a new link over the same
  >   connection (an iOS peripheral is not told that a central left). The old link is dropped without a goodbye. The
  >   new one sends our LINK_HELLO and stays in Hello until the neighbor's first frame other than LINK_HELLO (its
  >   LINK_KEEPALIVE at Ready), within 5 s. Otherwise it backs off like any hello timeout. Every link sends one
  >   LINK_KEEPALIVE when it becomes Ready.

### 05-wire-format.md §5.2, line 32
- Before: `| 0x02 | LINK_KEEPALIVE | — (sent only when idle 20 s) |`
- After: `| 0x02 | LINK_KEEPALIVE | — (sent once when the link becomes Ready, then when idle 20 s) |`

### 08-stability.md §8.1, line 17
- Before: ``| Liveness | `LINK_KEEPALIVE` after 20 s idle; link closed after 45 s without any frame (tune). |``
- After: ``| Liveness | `LINK_KEEPALIVE` once at Ready and after 20 s idle; link closed after 45 s without a frame other than `LINK_HELLO` (tune). A link reopened by the neighbor's new `LINK_HELLO` is Ready only on the neighbor's next other frame, within 5 s. |``

## Compatibility with older builds
A peer on 9fc76c1 or earlier never sends the LINK_KEEPALIVE at Ready.
- **Normal path:** unchanged. Neither side waits for proof.
- **Reopen with traffic:** the old peer's first Mesh or Ack frame is the proof, a short delay.
- **Idle reopen:** no frame comes within 5 s. Our reopen side times out and reconnects (as central) or hangs up
  (as peripheral). The fresh connection then goes through the normal path. Cost: about 5 s plus a reconnect, not
  a failure.
- **The new KEEPALIVE at an old peer:** a known frame that the old reducer ignores (`ControlFrame.KeepAlive ->
  Next(state)`). It also resets the old peer's silence window, which is harmless.
- **B2:** purely local.
- **Optional gate:** send `protoMax = 2` in LINK_HELLO and apply B1's wait only to a neighbor with `protoMax ≥ 2`.
  This uses an existing field, but touches the version check (`PROTOCOL_VERSION in protoMin..protoMax`). Not
  proposed for M2: the matrix always runs one build on both phones, and nothing has shipped.

## Test plan

### Unit tests (reducer)
- A reopen leaves the new link in Hello with `HelloTimeout` armed.
- A KeepAlive, an Ack, a Mesh frame (through the reader's "peer frame seen") or a Close takes it to Ready.
- The duplicate rule runs at that Ready.
- The timeout gives `lost` + Disconnect (a central backs off).
- A repeated HELLO with the same nonce on a Ready link stays ignored.

### Unit tests (writer and reader)
- One KEEPALIVE is queued at Ready, before any mesh frame, in both paths.
- B2:
  - a Ready link that receives only LINK_HELLOs every 5 s gets `Silent` at 45 s (today: never);
  - one KeepAlive at 40 s moves `Silent` to 85 s;
  - a long mesh frame whose segments trickle in over 50 s is not silent.

### Fake end-to-end (core:transport androidHostTest)
- A peer that sends a new LINK_HELLO on our Ready link and never takes ours (D6 inverted, with the R4 reader fix
  reverted on the peer model): we close in about 5 s and reconnect on a fresh connection.

### False-close checks
- A healthy idle reopen: Ready in under 1 s, still up after 60 s with no traffic.
- The same with 2 s added per frame in the fake: still Ready.
- A burst (100 messages) during a reopen: nothing lost, no close.
- An idle Ready link with keepalives every 20 s for 10 min: no `Silent`. The same with 10 s added delivery delay:
  no `Silent`.
- A peer on the old build (no KEEPALIVE at Ready): an idle reopen costs one reconnect, a busy one none.

### Device reruns (validation engineer)
- **D runs in both roles**, including Pixel-peripheral drops (the D5/D6 pattern). Before this change, also add a
  run with the R4 reader fix disabled, if the debug tools allow it, to show the reopen side recovering by itself.
- **K2b, K3, K7, K8:** recovery timing through reopens and relaunches.
- **B1-B6:** how often reopens happen, and no false closes under bursts.
- **An idle run of at least 5 min:** no `Silent`, no reconnects.
- Captured tags as today (`BleRadio`, `LinkManager`, `BluetoothGattServer`), plus the iPhone's BleRadio log, which
  D6 lacked.
