package com.yet1other.bit.transport.link

import com.yet1other.bit.common.state.Next
import com.yet1other.bit.common.state.Reducer
import com.yet1other.bit.transport.LinkId
import com.yet1other.bit.transport.LinkInfo
import com.yet1other.bit.transport.LinkRole
import com.yet1other.bit.transport.Bearer
import com.yet1other.bit.transport.PeerId
import com.yet1other.bit.transport.frame.CloseReason
import com.yet1other.bit.transport.frame.ControlFrame
import com.yet1other.bit.transport.radio.RadioDeviceRef

/**
 * The peer link machine of architecture §4.1, M1 states only: Discovered, Connecting, GattSetup, Hello, Ready,
 * Closing, Backoff, Closed (no L2CAP upgrade before M7). One reducer owns every link of the phone.
 *
 * Discovered is not a link: it is [LinkManagerState.lastSeen]. Backoff is not a link either: it is a
 * [BackoffEntry] per neighbor (per device ref before the first hello), so a reconnect keeps its attempt count
 * across address changes. Closed means the link is gone from [LinkManagerState.links].
 */
enum class LinkPhase { Connecting, GattSetup, Hello, Ready, Closing }

data class Link(
    val id: LinkId,
    val ref: RadioDeviceRef,
    val role: LinkRole,
    val phase: LinkPhase,
    val maxSegment: Int = 0,
    val neighbor: PeerId? = null,
    /** Closing links that we close on purpose (duplicate, version, shutdown) do not back off. */
    val closeReason: CloseReason? = null,
    /** The neighbor's LINK_HELLO nonce: a HELLO with another one on a Ready link is a new link. */
    val peerNonce: List<Byte>? = null,
)

data class BackoffEntry(
    val ref: RadioDeviceRef.Remote,
    val attempt: Int,
    /** True while the backoff timer runs; false once it fired and a reconnect may start. */
    val waiting: Boolean,
)

/** Central links we open and peripheral links we accept (architecture §8.6; M1: one peer). */
data class LinkBudget(val central: Int = 1, val peripheral: Int = 2)

data class LinkManagerState(
    val self: PeerId,
    val running: Boolean = false,
    val adapterOn: Boolean = false,
    val links: Map<LinkId, Link> = emptyMap(),
    val backoff: Map<BackoffKey, BackoffEntry> = emptyMap(),
    /** Neighbor named by the last hello on a remote ref: a ref of a linked neighbor is not connected again. */
    val knownPeer: Map<RadioDeviceRef.Remote, PeerId> = emptyMap(),
    val lastSeen: Map<RadioDeviceRef.Remote, Long> = emptyMap(),
    val nextLinkId: Long = 1,
    val budget: LinkBudget = LinkBudget(),
    /** `sm_unexpected_event{machine=link}` (architecture §4: ignored and counted, never thrown). */
    val unexpectedEvents: Long = 0,
) {
    fun linkFor(ref: RadioDeviceRef): Link? = links.values.firstOrNull { it.ref == ref }

    val readyLinks: Map<LinkId, LinkInfo>
        get() = links.values.filter { it.phase == LinkPhase.Ready }.associate { link ->
            link.id to LinkInfo(link.id, link.role, Bearer.Gatt, link.neighbor!!, link.maxSegment)
        }
}

sealed interface BackoffKey {
    data class Peer(val peer: PeerId) : BackoffKey
    data class Ref(val ref: RadioDeviceRef.Remote) : BackoffKey
}

sealed interface LinkTimer {
    data class ConnectTimeout(val link: LinkId) : LinkTimer
    data class SetupTimeout(val link: LinkId) : LinkTimer
    data class HelloTimeout(val link: LinkId) : LinkTimer
    data class Healthy(val link: LinkId) : LinkTimer
    data class BackoffDone(val key: BackoffKey) : LinkTimer
}

sealed interface LinkEvent {
    data object Start : LinkEvent
    data object Stop : LinkEvent
    data class AdapterChanged(val on: Boolean) : LinkEvent
    data class Discovered(val ref: RadioDeviceRef.Remote, val nowMs: Long) : LinkEvent

    /** Only for [LinkUpRecorder]; the link machine ignores it, like every `atMs`. */
    data class Advertised(val ref: RadioDeviceRef.Remote, val atMs: Long) : LinkEvent
    data class CentralConnected(val ref: RadioDeviceRef.Remote) : LinkEvent
    data class CentralReady(val ref: RadioDeviceRef.Remote, val maxSegment: Int, val atMs: Long? = null) : LinkEvent
    data class PeripheralReady(val ref: RadioDeviceRef.Session, val maxSegment: Int, val atMs: Long? = null) : LinkEvent
    /**
     * [serviceMissing]: the device answered without our service, so its app is not running. Its sightings are
     * forgotten: the backoff then ends without a reconnect (the "not seen" exit), and the next connect waits for a
     * fresh advertisement of our service, which only a running app sends. Retrying on the old sighting escalated
     * the backoff to 8 s just when the app came back (review R2, finding 3).
     */
    data class GattFailed(val ref: RadioDeviceRef, val serviceMissing: Boolean = false) : LinkEvent
    data class Disconnected(val ref: RadioDeviceRef) : LinkEvent
    data class Control(val ref: RadioDeviceRef, val frame: ControlFrame) : LinkEvent

    /** No frame from the neighbor for the liveness window (architecture §8.1). */
    data class Silent(val ref: RadioDeviceRef) : LinkEvent

    /** A Closing link finished draining and was disconnected. */
    data class Drained(val link: LinkId) : LinkEvent
    data class Timer(val timer: LinkTimer, val nowMs: Long) : LinkEvent
}

sealed interface LinkEffect {
    data object StartScan : LinkEffect
    data object StopScan : LinkEffect
    data object StartAdvertising : LinkEffect
    data object StopAdvertising : LinkEffect
    data class Connect(val ref: RadioDeviceRef.Remote) : LinkEffect
    data class Disconnect(val ref: RadioDeviceRef) : LinkEffect

    /** Starts the link's writer; sends our LINK_HELLO first. */
    data class OpenLink(val link: LinkId, val ref: RadioDeviceRef, val maxSegment: Int) : LinkEffect

    /** Stops new frames, drains at most 2 s, sends LINK_CLOSE ([reason] != null), disconnects, then [LinkEvent.Drained]. */
    data class CloseLink(val link: LinkId, val ref: RadioDeviceRef, val reason: CloseReason?) : LinkEffect

    /** Drops the writer at once (the radio link is already gone). */
    data class DropLink(val link: LinkId) : LinkEffect
    data class StartTimer(val timer: LinkTimer, val delayMs: Long, val jitter: Boolean = false) : LinkEffect
    data class CancelTimer(val timer: LinkTimer) : LinkEffect
}

object LinkTimeouts {
    const val CONNECT_MS = 10_000L
    const val SETUP_MS = 15_000L
    const val HELLO_MS = 5_000L
    const val HEALTHY_MS = 60_000L
    const val NOT_SEEN_MS = 60_000L
    const val PROTOCOL_VERSION = 1

    /** 1, 2, 4, 8, 16, 30 s (±20 % jitter applied by the timer runner). */
    fun backoffMs(attempt: Int): Long = when (attempt) {
        1 -> 1_000L
        2 -> 2_000L
        3 -> 4_000L
        4 -> 8_000L
        5 -> 16_000L
        else -> 30_000L
    }
}

class LinkReducer : Reducer<LinkManagerState, LinkEvent, LinkEffect> {

    override fun reduce(state: LinkManagerState, event: LinkEvent): Next<LinkManagerState, LinkEffect> =
        when (event) {
            LinkEvent.Start -> start(state)
            LinkEvent.Stop -> stop(state)
            is LinkEvent.AdapterChanged -> adapter(state, event.on)
            is LinkEvent.Discovered -> discovered(state, event)
            is LinkEvent.Advertised -> Next(state)
            is LinkEvent.CentralConnected -> centralConnected(state, event.ref)
            is LinkEvent.CentralReady -> centralReady(state, event)
            is LinkEvent.PeripheralReady -> peripheralReady(state, event)
            is LinkEvent.GattFailed -> lost(forgetSighting(state, event), event.ref)
            is LinkEvent.Disconnected -> lost(state, event.ref)
            is LinkEvent.Silent -> silent(state, event.ref)
            is LinkEvent.Control -> control(state, event)
            is LinkEvent.Drained -> drained(state, event.link)
            is LinkEvent.Timer -> timer(state, event)
        }

    private fun start(state: LinkManagerState): Next<LinkManagerState, LinkEffect> {
        if (state.running) return unexpected(state)
        val effects = if (state.adapterOn) listOf(LinkEffect.StartAdvertising, LinkEffect.StartScan) else emptyList()
        return Next(state.copy(running = true), effects)
    }

    private fun stop(state: LinkManagerState): Next<LinkManagerState, LinkEffect> {
        if (!state.running) return unexpected(state)
        val effects = mutableListOf<LinkEffect>(LinkEffect.StopScan, LinkEffect.StopAdvertising)
        val links = mutableMapOf<LinkId, Link>()
        for (link in state.links.values) {
            effects += timersOf(link.id).map(LinkEffect::CancelTimer)
            if (link.phase == LinkPhase.Hello || link.phase == LinkPhase.Ready) {
                // Open links drain and say goodbye; they leave the map on Drained.
                links[link.id] = link.copy(phase = LinkPhase.Closing, closeReason = CloseReason.Shutdown)
                effects += LinkEffect.CloseLink(link.id, link.ref, CloseReason.Shutdown)
            } else if (link.phase == LinkPhase.Closing) {
                links[link.id] = link
            } else {
                effects += LinkEffect.Disconnect(link.ref)
                effects += LinkEffect.DropLink(link.id)
            }
        }
        state.backoff.keys.forEach { effects += LinkEffect.CancelTimer(LinkTimer.BackoffDone(it)) }
        return Next(state.copy(running = false, links = links, backoff = emptyMap()), effects)
    }

    private fun adapter(state: LinkManagerState, on: Boolean): Next<LinkManagerState, LinkEffect> {
        if (on == state.adapterOn) return Next(state)
        if (on) {
            val effects = if (state.running) listOf(LinkEffect.StartAdvertising, LinkEffect.StartScan) else emptyList()
            return Next(state.copy(adapterOn = true), effects)
        }
        // Bluetooth off: every link is gone at once, backoff and sightings are void (architecture §7.5).
        val effects = mutableListOf<LinkEffect>()
        state.links.values.forEach { link ->
            effects += LinkEffect.DropLink(link.id)
            effects += timersOf(link.id).map(LinkEffect::CancelTimer)
        }
        state.backoff.keys.forEach { effects += LinkEffect.CancelTimer(LinkTimer.BackoffDone(it)) }
        return Next(
            state.copy(adapterOn = false, links = emptyMap(), backoff = emptyMap(), lastSeen = emptyMap()),
            effects,
        )
    }

    private fun discovered(state: LinkManagerState, event: LinkEvent.Discovered): Next<LinkManagerState, LinkEffect> {
        val seen = state.copy(lastSeen = state.lastSeen + (event.ref to event.nowMs))
        return if (admits(seen, event.ref)) connect(seen, event.ref) else Next(seen)
    }

    /** Admission (architecture §8.1): budget free, neighbor not in backoff, not already linked by PeerId. */
    private fun admits(state: LinkManagerState, ref: RadioDeviceRef.Remote): Boolean {
        if (!state.running || !state.adapterOn) return false
        if (state.linkFor(ref) != null) return false
        if (state.backoff[BackoffKey.Ref(ref)]?.waiting == true) return false
        val peer = state.knownPeer[ref]
        if (peer != null) {
            if (state.backoff[BackoffKey.Peer(peer)]?.waiting == true) return false
            if (state.links.values.any { it.neighbor == peer && it.phase != LinkPhase.Closing }) return false
        }
        val centrals = state.links.values.count { it.role == LinkRole.Central && it.phase != LinkPhase.Closing }
        return centrals < state.budget.central
    }

    private fun connect(state: LinkManagerState, ref: RadioDeviceRef.Remote): Next<LinkManagerState, LinkEffect> {
        val id = LinkId(state.nextLinkId)
        val link = Link(id, ref, LinkRole.Central, LinkPhase.Connecting)
        return Next(
            state.copy(links = state.links + (id to link), nextLinkId = state.nextLinkId + 1),
            listOf(
                LinkEffect.Connect(ref),
                LinkEffect.StartTimer(LinkTimer.ConnectTimeout(id), LinkTimeouts.CONNECT_MS),
            ),
        )
    }

    private fun centralConnected(state: LinkManagerState, ref: RadioDeviceRef.Remote): Next<LinkManagerState, LinkEffect> {
        val link = state.linkFor(ref)?.takeIf { it.phase == LinkPhase.Connecting } ?: return unexpected(state)
        return Next(
            state.update(link.copy(phase = LinkPhase.GattSetup)),
            listOf(
                LinkEffect.CancelTimer(LinkTimer.ConnectTimeout(link.id)),
                LinkEffect.StartTimer(LinkTimer.SetupTimeout(link.id), LinkTimeouts.SETUP_MS),
            ),
        )
    }

    private fun centralReady(state: LinkManagerState, event: LinkEvent.CentralReady): Next<LinkManagerState, LinkEffect> {
        val link = state.linkFor(event.ref)
            ?.takeIf { it.phase == LinkPhase.GattSetup || it.phase == LinkPhase.Connecting }
            ?: return unexpected(state)
        return Next(
            state.update(link.copy(phase = LinkPhase.Hello, maxSegment = event.maxSegment)),
            listOf(
                LinkEffect.CancelTimer(LinkTimer.ConnectTimeout(link.id)),
                LinkEffect.CancelTimer(LinkTimer.SetupTimeout(link.id)),
                LinkEffect.OpenLink(link.id, link.ref, event.maxSegment),
                LinkEffect.StartTimer(LinkTimer.HelloTimeout(link.id), LinkTimeouts.HELLO_MS),
            ),
        )
    }

    private fun peripheralReady(state: LinkManagerState, event: LinkEvent.PeripheralReady): Next<LinkManagerState, LinkEffect> {
        if (!state.running || !state.adapterOn) return Next(state, listOf(LinkEffect.Disconnect(event.ref)))
        if (state.linkFor(event.ref) != null) return unexpected(state)
        val id = LinkId(state.nextLinkId)
        val link = Link(id, event.ref, LinkRole.Peripheral, LinkPhase.Hello, maxSegment = event.maxSegment)
        return Next(
            state.copy(links = state.links + (id to link), nextLinkId = state.nextLinkId + 1),
            listOf(
                LinkEffect.OpenLink(id, event.ref, event.maxSegment),
                LinkEffect.StartTimer(LinkTimer.HelloTimeout(id), LinkTimeouts.HELLO_MS),
            ),
        )
    }

    private fun control(state: LinkManagerState, event: LinkEvent.Control): Next<LinkManagerState, LinkEffect> {
        val link = state.linkFor(event.ref) ?: return unexpected(state)
        return when (val frame = event.frame) {
            is ControlFrame.Hello -> hello(state, link, frame)
            is ControlFrame.Close -> {
                if (link.phase == LinkPhase.Closing) return Next(state)
                // The neighbor closes on purpose: no LINK_CLOSE back, no backoff.
                Next(
                    state.update(link.copy(phase = LinkPhase.Closing, closeReason = frame.reason)),
                    timersOf(link.id).map(LinkEffect::CancelTimer) + LinkEffect.CloseLink(link.id, link.ref, null),
                )
            }
            ControlFrame.KeepAlive -> Next(state)
            is ControlFrame.Ack -> Next(state) // the link manager routes acks around the reducer
        }
    }

    private fun hello(state: LinkManagerState, link: Link, hello: ControlFrame.Hello): Next<LinkManagerState, LinkEffect> {
        if (link.phase == LinkPhase.Ready && link.peerNonce != null && link.peerNonce != hello.linkNonce.toList()) {
            return reopened(state, link, hello)
        }
        if (link.phase != LinkPhase.Hello) return unexpected(state)
        val effects = mutableListOf<LinkEffect>(LinkEffect.CancelTimer(LinkTimer.HelloTimeout(link.id)))
        val versionOk = LinkTimeouts.PROTOCOL_VERSION in hello.protoMin..hello.protoMax
        if (!versionOk || hello.peerIdHint == state.self) {
            val closing = link.copy(phase = LinkPhase.Closing, closeReason = CloseReason.Version)
            return Next(state.update(closing), effects + LinkEffect.CloseLink(link.id, link.ref, CloseReason.Version))
        }
        val neighbor = hello.peerIdHint
        var next = state.update(link.copy(neighbor = neighbor, peerNonce = hello.linkNonce.toList()))
        if (link.ref is RadioDeviceRef.Remote) next = next.copy(knownPeer = next.knownPeer + (link.ref to neighbor))

        // Duplicate links (architecture §4.1): keep the one whose central is the lower PeerId, so both phones
        // pick the same link without a round trip. With the same central on both, keep the newer one: a central
        // opens a second connection to the same peripheral only after its first one is gone, and an iOS
        // peripheral gets no disconnect callback, so the older link is a dead one it still counts as Ready
        // (measured: 45 s of refused reconnects until its silence timeout, device run 2026-12-01).
        val candidates = next.links.values.filter {
            it.neighbor == neighbor && (it.phase == LinkPhase.Ready || it.id == link.id)
        }
        val winner = candidates.minWith(compareBy<Link>({ centralOf(state.self, it) }, { -it.id.value }))
        for (loser in candidates) {
            if (loser.id == winner.id) continue
            next = next.update(loser.copy(phase = LinkPhase.Closing, closeReason = CloseReason.Duplicate))
            effects += timersOf(loser.id).map(LinkEffect::CancelTimer)
            effects += LinkEffect.CloseLink(loser.id, loser.ref, CloseReason.Duplicate)
        }
        if (winner.id == link.id) {
            next = next.update(next.links.getValue(link.id).copy(phase = LinkPhase.Ready))
            effects += LinkEffect.StartTimer(LinkTimer.Healthy(link.id), LinkTimeouts.HEALTHY_MS)
        }
        return Next(next, effects)
    }

    /**
     * The neighbor sent a new LINK_HELLO on a link we count as Ready: it reconnected over the same radio ref
     * before we saw the old connection go (an iOS peripheral keeps the session of a central and is not told it
     * left). Drop the stale link without a goodbye and answer on a new one (device run 2026-12-01: 17 s lost).
     */
    private fun reopened(state: LinkManagerState, stale: Link, hello: ControlFrame.Hello): Next<LinkManagerState, LinkEffect> {
        val id = LinkId(state.nextLinkId)
        val fresh = Link(id, stale.ref, stale.role, LinkPhase.Hello, maxSegment = stale.maxSegment)
        val effects = timersOf(stale.id).map(LinkEffect::CancelTimer) +
            LinkEffect.DropLink(stale.id) +
            LinkEffect.OpenLink(id, stale.ref, stale.maxSegment)
        val next = state.copy(links = state.links - stale.id + (id to fresh), nextLinkId = state.nextLinkId + 1)
        val answered = hello(next, fresh, hello)
        return Next(answered.state, effects + answered.effects)
    }

    private fun forgetSighting(state: LinkManagerState, event: LinkEvent.GattFailed): LinkManagerState {
        val ref = event.ref as? RadioDeviceRef.Remote ?: return state
        return if (event.serviceMissing) state.copy(lastSeen = state.lastSeen - ref) else state
    }

    private fun silent(state: LinkManagerState, ref: RadioDeviceRef): Next<LinkManagerState, LinkEffect> {
        val link = state.linkFor(ref)?.takeIf { it.phase == LinkPhase.Ready } ?: return Next(state)
        // A dead link: disconnect without a drain and back off like a supervision timeout.
        return lost(state, ref, extra = listOf(LinkEffect.Disconnect(link.ref)))
    }

    /** Disconnect, GATT failure, timeouts: the link is gone; a central link backs off (Ready → Backoff). */
    private fun lost(
        state: LinkManagerState,
        ref: RadioDeviceRef,
        extra: List<LinkEffect> = emptyList(),
    ): Next<LinkManagerState, LinkEffect> {
        val link = state.linkFor(ref) ?: return Next(state) // already removed (Drained, adapter off)
        val effects = mutableListOf<LinkEffect>()
        effects += extra
        effects += LinkEffect.DropLink(link.id)
        effects += timersOf(link.id).map(LinkEffect::CancelTimer)
        var next = state.copy(links = state.links - link.id)
        val onPurpose = link.phase == LinkPhase.Closing && link.closeReason != null
        if (link.role == LinkRole.Central && !onPurpose && state.running && state.adapterOn) {
            val remote = link.ref as RadioDeviceRef.Remote
            val key = link.neighbor?.let(BackoffKey::Peer) ?: BackoffKey.Ref(remote)
            val attempt = (state.backoff[key]?.attempt ?: 0) + 1
            next = next.copy(backoff = next.backoff + (key to BackoffEntry(remote, attempt, waiting = true)))
            effects += LinkEffect.StartTimer(LinkTimer.BackoffDone(key), LinkTimeouts.backoffMs(attempt), jitter = true)
        }
        return Next(next, effects)
    }

    private fun drained(state: LinkManagerState, id: LinkId): Next<LinkManagerState, LinkEffect> {
        val link = state.links[id] ?: return Next(state)
        return Next(state.copy(links = state.links - id), timersOf(id).map(LinkEffect::CancelTimer) + LinkEffect.DropLink(id))
    }

    private fun timer(state: LinkManagerState, event: LinkEvent.Timer): Next<LinkManagerState, LinkEffect> =
        when (val t = event.timer) {
            is LinkTimer.ConnectTimeout -> timeout(state, t.link, LinkPhase.Connecting)
            is LinkTimer.SetupTimeout -> timeout(state, t.link, LinkPhase.GattSetup)
            is LinkTimer.HelloTimeout -> timeout(state, t.link, LinkPhase.Hello)
            is LinkTimer.Healthy -> {
                val link = state.links[t.link]?.takeIf { it.phase == LinkPhase.Ready }
                if (link == null) {
                    Next(state)
                } else {
                    val keys = buildSet {
                        link.neighbor?.let { add(BackoffKey.Peer(it)) }
                        (link.ref as? RadioDeviceRef.Remote)?.let { add(BackoffKey.Ref(it)) }
                    }
                    Next(state.copy(backoff = state.backoff - keys))
                }
            }
            is LinkTimer.BackoffDone -> backoffDone(state, t.key, event.nowMs)
        }

    private fun timeout(state: LinkManagerState, id: LinkId, phase: LinkPhase): Next<LinkManagerState, LinkEffect> {
        val link = state.links[id]?.takeIf { it.phase == phase } ?: return Next(state) // stale timer
        return lost(state, link.ref, extra = listOf(LinkEffect.Disconnect(link.ref)))
    }

    private fun backoffDone(state: LinkManagerState, key: BackoffKey, nowMs: Long): Next<LinkManagerState, LinkEffect> {
        val entry = state.backoff[key] ?: return Next(state)
        val seenAt = state.lastSeen[entry.ref]
        if (seenAt == null || nowMs - seenAt >= LinkTimeouts.NOT_SEEN_MS) {
            // Backoff → [*]: the device was not seen for 60 s (its address may have rotated).
            return Next(state.copy(backoff = state.backoff - key))
        }
        val released = state.copy(backoff = state.backoff + (key to entry.copy(waiting = false)))
        return if (admits(released, entry.ref)) connect(released, entry.ref) else Next(released)
    }

    private fun timersOf(id: LinkId): List<LinkTimer> = listOf(
        LinkTimer.ConnectTimeout(id),
        LinkTimer.SetupTimeout(id),
        LinkTimer.HelloTimeout(id),
        LinkTimer.Healthy(id),
    )

    private fun centralOf(self: PeerId, link: Link): PeerId =
        if (link.role == LinkRole.Central) self else link.neighbor!!

    private fun LinkManagerState.update(link: Link) = copy(links = links + (link.id to link))

    private fun unexpected(state: LinkManagerState) = Next<LinkManagerState, LinkEffect>(
        state.copy(unexpectedEvents = state.unexpectedEvents + 1),
    )
}
