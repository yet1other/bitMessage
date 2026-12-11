package com.yet1other.bit.mesh

import com.yet1other.bit.mesh.wire.PacketId
import com.yet1other.bit.mesh.wire.PacketType
import com.yet1other.bit.mesh.wire.SignedBroadcast
import com.yet1other.bit.transport.HopAck
import com.yet1other.bit.transport.LinkId
import com.yet1other.bit.transport.LinkManager
import com.yet1other.bit.transport.PeerId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Packet codec, dedup, fragments (architecture §2.2). M1: one hop, directed packets only, no relay
 * (relay, announces and the peer directory are M3). Knows nothing about Noise or the database.
 */
interface MeshRouter {
    /** After dedup, the clock-skew check and reassembly; only packets for this phone. */
    val received: Flow<ReceivedPacket>

    /** Peers with a Ready link, by their LINK_HELLO hint (unauthenticated; the `PeerDirectory` of M3 replaces it). */
    val neighbors: StateFlow<Set<PeerId>>

    /** The Ready link to each neighbor. A new [LinkId] for a peer means a new link (ADR-029 resets its session). */
    val neighborLinks: StateFlow<Map<PeerId, LinkId>>

    val counters: StateFlow<MeshCounters>

    /** Hop acks from neighbors (ADR-028), by packet id. */
    val hopAcks: Flow<HopAck>

    /** Packet ids whose frame left our link queue (the hop-ack timer starts then, ADR-028). */
    val written: Flow<Long>

    /**
     * The session layer opened [packet] (addressed to us) in the session with [epoch]: hop-ack it and every
     * fragment that carried it (ADR-028). Packets for us are never acked before this.
     */
    fun ackOpened(packet: ReceivedPacket, epoch: Int)

    /** Directed send to a neighbor; fragments when the packet would exceed 1 024 B. Never suspends. */
    fun sendDirected(to: PeerId, type: PacketType, payload: ByteArray, padded: Boolean = false): MeshSendResult

    /**
     * Signs [payload] with the router's [PacketSigner] and queues it once on every Ready link, initial TTL 7
     * (architecture §5.5, §5.7). Never suspends. No hop ack, no retry: a broadcast is fire and forget (ADR-011:
     * never in the Outbox). Throws [IllegalStateException] on a router made without a signer (a wiring error).
     * The default (for test doubles of other modules) throws [UnsupportedOperationException].
     */
    fun broadcast(payload: SignedBroadcast): BroadcastResult =
        throw UnsupportedOperationException("this MeshRouter does not broadcast")
}

sealed interface BroadcastResult {
    /** Queued on [links] (every Ready link whose queue took it) as the one packet [packetId]. */
    data class Sent(val packetId: PacketId, val links: List<LinkId>) : BroadcastResult

    /** No Ready link: nobody nearby to hear it. */
    data object NoNeighbors : BroadcastResult

    /** Every Ready link's broadcast queue was full. */
    data object Backpressure : BroadcastResult
}

data class ReceivedPacket(
    val type: PacketType,
    val sender: PeerId,
    val packetId: PacketId,
    /** 0 = came straight from the sender (nearby). */
    val hops: Int,
    val ingress: LinkId,
    val payload: ByteArray,
    val sentAtEpochMs: Long,
    /** The packet id of every packet that carried it (its fragments; itself when not fragmented). */
    val parts: List<PacketId> = listOf(packetId),
)

sealed interface MeshSendResult {
    /**
     * Queued on [link] toward the peer. [packetIds]: every packet of this attempt (one unless fragmented); the
     * attempt is hop-acked when all of them are (ADR-028).
     */
    data class Sent(val packetIds: List<PacketId>, val link: LinkId) : MeshSendResult
    data object NoRoute : MeshSendResult
    data object Backpressure : MeshSendResult
}

/** The mesh counters of architecture §9.3 that M1 has. */
data class MeshCounters(
    val packetsIn: Long = 0,
    val packetsOut: Long = 0,
    val dedupDrops: Long = 0,
    val versionDrops: Long = 0,
    val clockSkewDrops: Long = 0,
    val malformedDrops: Long = 0,
    val notForMeDrops: Long = 0,
    val fragmentTimeouts: Long = 0,
    val hopAcksSent: Long = 0,
    val hopAcksReceived: Long = 0,
)

/** One router per runtime run, for the identity the vault returned. */
fun interface MeshRouterFactory {
    /** A router without signing: it cannot [MeshRouter.broadcast] and delivers no broadcast (M1, M2). */
    fun create(self: PeerId, links: LinkManager, scope: CoroutineScope): MeshRouter

    /**
     * A router that signs its broadcasts with [signer] (its `self` is [PacketSigner.self]) and delivers only
     * broadcasts that [verifier] accepts (M3). The default refuses, so a test factory written as a lambda fails
     * loudly instead of building an unsigned router; the app's factory overrides it.
     */
    fun createSigned(signer: PacketSigner, verifier: PacketVerifier, links: LinkManager, scope: CoroutineScope): MeshRouter =
        throw UnsupportedOperationException("this MeshRouterFactory makes unsigned routers only")
}
