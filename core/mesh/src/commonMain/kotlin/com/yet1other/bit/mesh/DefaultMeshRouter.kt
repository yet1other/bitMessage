package com.yet1other.bit.mesh

import com.yet1other.bit.common.bytes.Decoded
import com.yet1other.bit.common.bytes.readLongAt
import com.yet1other.bit.common.state.MonotonicClock
import com.yet1other.bit.common.state.RandomBytes
import com.yet1other.bit.common.state.WallClock
import com.yet1other.bit.mesh.wire.FragmentAssembler
import com.yet1other.bit.mesh.wire.FragmentPayload
import com.yet1other.bit.mesh.wire.Fragments
import com.yet1other.bit.mesh.wire.MeshPacket
import com.yet1other.bit.mesh.wire.PacketCodec
import com.yet1other.bit.mesh.wire.PacketId
import com.yet1other.bit.mesh.wire.PacketType
import com.yet1other.bit.mesh.wire.SeenSet
import com.yet1other.bit.transport.Channel
import com.yet1other.bit.transport.InboundFrame
import com.yet1other.bit.transport.LinkManager
import com.yet1other.bit.transport.PeerId
import com.yet1other.bit.transport.SendResult
import com.yet1other.bit.transport.TrafficClass
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * The M1 router. One coroutine in [scope] consumes the inbound frames, so the seen-set and the fragment
 * assembler are confined to it (they are never shared or published). [sendDirected] runs on the caller's
 * coroutine and touches only immutable snapshots and the link manager's non-blocking send.
 */
class DefaultMeshRouter(
    private val self: PeerId,
    private val links: LinkManager,
    scope: CoroutineScope,
    private val clock: MonotonicClock,
    private val wall: WallClock,
    private val random: RandomBytes,
) : MeshRouter {

    private val seen = SeenSet()
    private val assembler = FragmentAssembler()
    private val receivedFlow = MutableSharedFlow<ReceivedPacket>(extraBufferCapacity = 64)
    private val mutableCounters = MutableStateFlow(MeshCounters())

    override val received: Flow<ReceivedPacket> = receivedFlow.asSharedFlow()
    override val counters: StateFlow<MeshCounters> = mutableCounters.asStateFlow()
    override val neighbors: StateFlow<Set<PeerId>> =
        links.links.map { ready -> ready.values.map { it.neighborHint }.toSet() }
            .stateIn(scope, SharingStarted.Eagerly, emptySet())

    init {
        scope.launch { links.inbound.collect { onFrame(it) } }
    }

    override fun sendDirected(to: PeerId, type: PacketType, payload: ByteArray): MeshSendResult {
        val link = links.links.value.values.firstOrNull { it.neighborHint == to } ?: return MeshSendResult.NoRoute
        val packets = if (Fragments.fitsOnePacket(payload.size, directed = true)) {
            listOf(packet(to, type, payload))
        } else {
            Fragments.split(newId(), type, payload).map { packet(to, PacketType.Fragment, it.encode()) }
        }
        for (packet in packets) {
            when (links.send(link.id, Channel.Mesh, PacketCodec.encode(packet), TrafficClass.Directed)) {
                SendResult.Queued -> mutableCounters.update { it.copy(packetsOut = it.packetsOut + 1) }
                SendResult.QueueFull -> return MeshSendResult.Backpressure
                SendResult.LinkGone -> return MeshSendResult.NoRoute
            }
        }
        return MeshSendResult.Sent(packets.first().packetId)
    }

    private fun packet(to: PeerId, type: PacketType, payload: ByteArray) = MeshPacket(
        type = type,
        initialTtl = MeshPacket.MAX_TTL,
        hops = 0,
        padded = false,
        fragmentOfSigned = false,
        timestampMs = wall.nowEpochMs(),
        packetId = PacketId(newId()),
        sender = self,
        recipient = to,
        payload = payload,
        signature = null,
    )

    private fun newId(): Long = random.next(8).readLongAt(0)

    private suspend fun onFrame(frame: InboundFrame) {
        if (frame.channel != Channel.Mesh) return
        val packet = when (val decoded = PacketCodec.decode(frame.bytes)) {
            is Decoded.Ok -> decoded.value
            is Decoded.Malformed -> {
                if (decoded.reason == PacketCodec.VERSION_MISMATCH) count { copy(versionDrops = versionDrops + 1) }
                else count { copy(malformedDrops = malformedDrops + 1) }
                return
            }
        }
        if (abs(packet.timestampMs - wall.nowEpochMs()) > MAX_SKEW_MS) {
            count { copy(clockSkewDrops = clockSkewDrops + 1) }
            return
        }
        val now = clock.nowMs()
        if (!seen.firstSeen(packet.sender, packet.packetId, now)) {
            count { copy(dedupDrops = dedupDrops + 1) }
            return
        }
        if (packet.recipient != self) {
            // M1 has no relay: a packet for someone else (or a broadcast) is not ours to process.
            count { copy(notForMeDrops = notForMeDrops + 1) }
            return
        }
        count { copy(packetsIn = packetsIn + 1) }
        val received = if (packet.type == PacketType.Fragment) {
            val fragment = when (val f = FragmentPayload.decode(packet.payload)) {
                is Decoded.Ok -> f.value
                is Decoded.Malformed -> {
                    count { copy(malformedDrops = malformedDrops + 1) }
                    return
                }
            }
            val whole = assembler.add(packet, fragment, now)
            count { copy(fragmentTimeouts = assembler.timeouts) }
            whole ?: return
            ReceivedPacket(whole.type, whole.sender, whole.packetId, whole.hops, frame.link, whole.payload, whole.timestampMs)
        } else {
            ReceivedPacket(packet.type, packet.sender, packet.packetId, packet.hops, frame.link, packet.payload, packet.timestampMs)
        }
        receivedFlow.emit(received)
    }

    private inline fun count(change: MeshCounters.() -> MeshCounters) = mutableCounters.update(change)

    private companion object {
        /** Architecture §5.7: packets more than 15 min from local time are dropped. */
        const val MAX_SKEW_MS = 15 * 60_000L
    }
}
