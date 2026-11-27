package com.yet1other.bit.mesh

import com.yet1other.bit.mesh.wire.PacketId
import com.yet1other.bit.mesh.wire.PacketType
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

    /** M1 reachability: peers with a Ready link (the `PeerDirectory` of M3 replaces it). */
    val neighbors: StateFlow<Set<PeerId>>

    val counters: StateFlow<MeshCounters>

    /** Directed send to a neighbor; fragments when the packet would exceed 1 024 B. Never suspends. */
    fun sendDirected(to: PeerId, type: PacketType, payload: ByteArray): MeshSendResult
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
)

sealed interface MeshSendResult {
    /** Queued on a Ready link toward the peer; [packetId] of the first packet (the only one unless fragmented). */
    data class Sent(val packetId: PacketId) : MeshSendResult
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
)

/** One router per runtime run, for the identity the vault returned. */
fun interface MeshRouterFactory {
    fun create(self: PeerId, links: LinkManager, scope: CoroutineScope): MeshRouter
}
