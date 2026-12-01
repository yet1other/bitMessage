package com.yet1other.bit.protocol

import com.yet1other.bit.common.state.MonotonicClock
import com.yet1other.bit.crypto.Ed25519
import com.yet1other.bit.crypto.X25519
import com.yet1other.bit.mesh.MeshCounters
import com.yet1other.bit.mesh.MeshRouter
import com.yet1other.bit.mesh.MeshSendResult
import com.yet1other.bit.mesh.ReceivedPacket
import com.yet1other.bit.mesh.wire.PacketId
import com.yet1other.bit.mesh.wire.PacketType
import com.yet1other.bit.transport.HopAck
import com.yet1other.bit.transport.LinkId
import com.yet1other.bit.transport.PeerId
import com.yet1other.bit.vault.IdentityKeys
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent

/** A one-hop in-memory mesh between two session managers: no radio, no loss unless [drop] says so. */
internal class FakeMesh(val self: PeerId, scope: CoroutineScope) : MeshRouter {
    lateinit var other: FakeMesh
    val inbox = MutableSharedFlow<ReceivedPacket>(extraBufferCapacity = 256)
    val links = MutableStateFlow<Map<PeerId, LinkId>>(emptyMap())

    /** Every packet this side sent, in order. */
    val sent = mutableListOf<ReceivedPacket>()

    /** True = the packet is lost on the way. */
    var drop: (PacketType, ByteArray) -> Boolean = { _, _ -> false }

    /** While true, sent packets wait here; [release] delivers them. */
    var hold = false
    private val held = mutableListOf<ReceivedPacket>()

    fun release() {
        hold = false
        held.forEach { other.inbox.tryEmit(it) }
        held.clear()
    }
    private var nextId = 1L

    override val received: Flow<ReceivedPacket> = inbox
    override val neighborLinks: StateFlow<Map<PeerId, LinkId>> = links
    override val neighbors: StateFlow<Set<PeerId>> = links.map { it.keys }.stateIn(scope, SharingStarted.Eagerly, emptySet())
    override val counters: StateFlow<MeshCounters> = MutableStateFlow(MeshCounters())
    override val hopAcks: Flow<HopAck> = emptyFlow()
    override val written: Flow<Long> = emptyFlow()

    override fun sendDirected(to: PeerId, type: PacketType, payload: ByteArray, padded: Boolean): MeshSendResult {
        val link = links.value[to] ?: return MeshSendResult.NoRoute
        val id = PacketId(nextId++)
        val packet = ReceivedPacket(type, self, id, 0, link, payload, 0)
        sent += packet
        when {
            drop(type, payload) -> Unit
            hold -> held += packet
            else -> other.inbox.tryEmit(packet)
        }
        return MeshSendResult.Sent(listOf(id), link)
    }

    /** Hop acks this side sent: (packet ids, epoch). */
    val acked = mutableListOf<Pair<List<Long>, Int>>()

    override fun ackOpened(packet: ReceivedPacket, epoch: Int) {
        acked += packet.parts.map { it.value } to epoch
    }

    /** Puts [packet] into this side's inbox as if it came over the air. */
    fun inject(packet: ReceivedPacket) {
        inbox.tryEmit(packet)
    }
}

internal class SessionPair(val a: SessionManager, val b: SessionManager, val ma: FakeMesh, val mb: FakeMesh)

/** Two session managers whose link becomes Ready on both at the same moment. */
internal fun TestScope.sessionPair(fallbackMs: Long = SessionManager.FALLBACK_MS, before: (FakeMesh, FakeMesh) -> Unit = { _, _ -> }): SessionPair {
    val clock = MonotonicClock { testScheduler.currentTime }
    val a = IdentityKeys(X25519.generate(), Ed25519.generate())
    val b = IdentityKeys(X25519.generate(), Ed25519.generate())
    val ma = FakeMesh(PeerId.of(a.peerId), backgroundScope)
    val mb = FakeMesh(PeerId.of(b.peerId), backgroundScope)
    ma.other = mb
    mb.other = ma
    before(ma, mb)
    val sa = SessionManager(a, ma, backgroundScope, clock, fallbackMs = fallbackMs)
    val sb = SessionManager(b, mb, backgroundScope, clock, fallbackMs = fallbackMs)
    runCurrent()
    ma.links.value = mapOf(mb.self to LinkId(1))
    mb.links.value = mapOf(ma.self to LinkId(1))
    return SessionPair(sa, sb, ma, mb)
}
