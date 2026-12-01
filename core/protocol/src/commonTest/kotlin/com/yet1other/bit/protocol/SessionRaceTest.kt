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
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Two session managers over an in-memory one-hop mesh (no radio), on virtual time. */
@OptIn(ExperimentalCoroutinesApi::class)
class SessionRaceTest {

    private class FakeMesh(val self: PeerId, private val scope: CoroutineScope) : MeshRouter {
        lateinit var other: FakeMesh
        val inbox = MutableSharedFlow<ReceivedPacket>(extraBufferCapacity = 256)
        val links = MutableStateFlow<Map<PeerId, LinkId>>(emptyMap())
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
            other.inbox.tryEmit(ReceivedPacket(type, self, id, 0, link, payload, 0))
            return MeshSendResult.Sent(listOf(id), link)
        }
    }

    private fun TestScope.pair(fallbackMs: Long): Pair<SessionManager, SessionManager> {
        val clock = MonotonicClock { testScheduler.currentTime }
        val a = IdentityKeys(X25519.generate(), Ed25519.generate())
        val b = IdentityKeys(X25519.generate(), Ed25519.generate())
        val ma = FakeMesh(PeerId.of(a.peerId), backgroundScope)
        val mb = FakeMesh(PeerId.of(b.peerId), backgroundScope)
        ma.other = mb
        mb.other = ma
        val sa = SessionManager(a, ma, backgroundScope, clock, fallbackMs = fallbackMs)
        val sb = SessionManager(b, mb, backgroundScope, clock, fallbackMs = fallbackMs)
        runCurrent()
        // The link becomes Ready on both phones at the same moment.
        ma.links.value = mapOf(mb.self to LinkId(1))
        mb.links.value = mapOf(ma.self to LinkId(1))
        return sa to sb
    }

    private suspend fun TestScope.assertOneWorkingSession(a: SessionManager, b: SessionManager) {
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(1, a.established.value.size, "A has a session")
        assertEquals(1, b.established.value.size, "B has a session")
        // Each side's last session is the same one: messages open both ways.
        val receivedByB = backgroundScope.async0 { b.received.first() }
        val receivedByA = backgroundScope.async0 { a.received.first() }
        runCurrent()
        assertEquals(SessionSendResult.Sent::class, a.send(a.established.value.single(), "hi".encodeToByteArray())::class)
        assertEquals(SessionSendResult.Sent::class, b.send(b.established.value.single(), "ho".encodeToByteArray())::class)
        runCurrent()
        assertEquals("hi", receivedByB.await().inner.decodeToString())
        assertEquals("ho", receivedByA.await().inner.decodeToString())
        assertEquals(0, a.counters.value.openFailures + b.counters.value.openFailures, "no message under a dead session")
    }

    @Test
    fun theLowerPeerIdInitiatesAndOneSessionForms() = runTest {
        val (a, b) = pair(fallbackMs = 5_000)
        assertOneWorkingSession(a, b)
        assertEquals(1, a.counters.value.handshakesStarted + b.counters.value.handshakesStarted, "only the lower initiated")
        assertEquals(2, a.counters.value.handshakesCompleted + b.counters.value.handshakesCompleted, "one handshake, seen by both")
    }

    @Test
    fun bothInitiatingAtOnceEndsWithOneSessionTheLowerPeerIdsHandshake() = runTest {
        // fallback 0: the higher PeerId initiates at once too, so both messages 1 cross (§4.2 tie-break).
        val (a, b) = pair(fallbackMs = 0)
        assertOneWorkingSession(a, b)
        assertEquals(2, a.counters.value.handshakesStarted + b.counters.value.handshakesStarted, "both initiated")
        assertEquals(2, a.counters.value.handshakesCompleted + b.counters.value.handshakesCompleted, "the higher one yielded")
        assertEquals(0, a.counters.value.handshakeFailures + b.counters.value.handshakeFailures)
    }
}

private fun <T> CoroutineScope.async0(block: suspend () -> T) = async(start = CoroutineStart.UNDISPATCHED) { block() }
