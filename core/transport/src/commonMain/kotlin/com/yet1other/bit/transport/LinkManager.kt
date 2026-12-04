package com.yet1other.bit.transport

import com.yet1other.bit.common.state.StateOwner
import com.yet1other.bit.transport.link.LinkEvent
import com.yet1other.bit.transport.link.LinkManagerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** Owns every link: discovery, role choice, duplicate detection, reconnect, teardown (architecture §2.1). */
interface LinkManager : StateOwner<LinkManagerState, LinkEvent> {
    /** Ready links only. Each has its own bounded queues; a slow link never blocks another. */
    val links: StateFlow<Map<LinkId, LinkInfo>>

    /** Whole frames from Ready links, Control frames excluded (the manager consumes them). */
    val inbound: Flow<InboundFrame>

    /**
     * Never suspends. [TrafficClass] picks the queue and its bound (architecture §8.5). [onWritten] runs when
     * the frame left the queue and went to the radio (the hop-ack timer starts then, ADR-028).
     */
    fun send(link: LinkId, channel: Channel, frame: ByteArray, cls: TrafficClass, onWritten: (() -> Unit)? = null): SendResult

    /** Hop acks received: the neighbor on [HopAck.link] has custody of these packets (ADR-028). */
    val hopAcks: Flow<HopAck>

    /**
     * The timed steps of every link that comes up, for device tests and simulations. The last 64 are replayed to a
     * new collector. Use [LinkUpEvent.atMs], not the time of collection: AdvertisementSeen is published together
     * with the ConnectStarted it led to, and is absent when that connect used a sighting from before the link loss.
     * A neighbor that sends a new LINK_HELLO on a Ready link opens a new link with only Ready: we do not see the
     * GATT setup of that reconnect.
     */
    val linkUps: Flow<LinkUpEvent>

    /** Sends LINK_ACK frames (32 ids each) for packets received on [link]. Never suspends; a full queue drops them. */
    fun sendHopAck(link: LinkId, packetIds: List<Long>, epoch: Int)

    /** Starts scanning, advertising and the radio event loop. Idempotent. */
    fun start()

    /** Closes every link (2 s drain) and stops the radio. */
    fun stop()

    /**
     * Hangs up every Ready link at the radio, with no LINK_CLOSE: to the other phone it is a lost connection.
     * Debug tools only (the device-test link drop); scanning and reconnecting go on as after any loss.
     */
    fun disconnectAll()
}

/** Creates the link manager of one runtime run: the identity is known only after the vault opened. */
fun interface LinkManagerFactory {
    fun create(self: PeerId, scope: CoroutineScope): LinkManager
}
