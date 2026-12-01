package com.yet1other.bit.protocol

import com.yet1other.bit.mesh.ReceivedPacket
import com.yet1other.bit.mesh.wire.PacketId
import com.yet1other.bit.mesh.wire.PacketType
import com.yet1other.bit.transport.LinkId
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** ADR-030: what a stray message may and may not change. */
@OptIn(ExperimentalCoroutinesApi::class)
class SessionRobustnessTest {

    private suspend fun TestScope.assertWorks(p: SessionPair, text: String) {
        val atB = backgroundScope.async(start = CoroutineStart.UNDISPATCHED) { p.b.received.first() }
        val atA = backgroundScope.async(start = CoroutineStart.UNDISPATCHED) { p.a.received.first() }
        assertIs<SessionSendResult.Sent>(p.a.send(p.mb.self, "$text a".encodeToByteArray()))
        assertIs<SessionSendResult.Sent>(p.b.send(p.ma.self, "$text b".encodeToByteArray()))
        runCurrent()
        assertEquals("$text a", atB.await().inner.decodeToString())
        assertEquals("$text b", atA.await().inner.decodeToString())
    }

    private fun SessionPair.message1(): ReceivedPacket =
        (ma.sent + mb.sent).first { it.type == PacketType.NoiseHandshake && it.payload[0].toInt() == 1 }

    @Test
    fun aReplayedMessage1DoesNotBreakAWorkingSession() = runTest {
        val p = sessionPair()
        advanceTimeBy(1_000)
        runCurrent()
        assertWorks(p, "before")
        val m1 = p.message1()
        val receiver = if (m1.sender == p.ma.self) p.mb else p.ma
        val completed = p.a.counters.value.handshakesCompleted + p.b.counters.value.handshakesCompleted

        receiver.inject(m1) // an attacker in range replays the message 1 it recorded
        runCurrent()
        assertWorks(p, "during") // the old session still carries traffic both ways

        advanceTimeBy(30_000) // the replayed handshake never finishes; its timeout passes
        runCurrent()
        assertWorks(p, "after")
        assertEquals(completed, p.a.counters.value.handshakesCompleted + p.b.counters.value.handshakesCompleted)
        assertEquals(setOf(p.mb.self), p.a.established.value)
        assertEquals(setOf(p.ma.self), p.b.established.value)
    }

    @Test
    fun onlyADirectUnreadableMessageRestartsAResponderWaitingForMessage3() = runTest {
        // Message 3 is lost: the initiator is done, the responder still waits.
        val p = sessionPair { ma, mb ->
            ma.drop = { type, payload -> type == PacketType.NoiseHandshake && payload[0].toInt() == 3 }
            mb.drop = ma.drop
        }
        advanceTimeBy(1_000)
        runCurrent()
        val (initiator, responder, rMesh) = if (p.a.established.value.isNotEmpty()) Triple(p.a, p.b, p.mb) else Triple(p.b, p.a, p.ma)
        assertEquals(1, initiator.established.value.size)
        assertEquals(0, responder.established.value.size)
        val startedBefore = responder.counters.value.handshakesStarted
        val unreadable = ReceivedPacket(PacketType.NoiseTransport, rMesh.other.self, PacketId(999), 0, LinkId(1), ByteArray(64), 0)

        rMesh.inject(ReceivedPacket(unreadable.type, unreadable.sender, PacketId(1000), hops = 2, ingress = LinkId(1), payload = unreadable.payload, sentAtEpochMs = 0))
        rMesh.inject(ReceivedPacket(unreadable.type, unreadable.sender, PacketId(1001), hops = 0, ingress = LinkId(7), payload = unreadable.payload, sentAtEpochMs = 0))
        runCurrent()
        assertEquals(startedBefore, responder.counters.value.handshakesStarted, "relayed or on another link: no change")

        rMesh.inject(unreadable)
        runCurrent()
        assertEquals(startedBefore + 1, responder.counters.value.handshakesStarted, "direct, on the session's link: restart")

        // After its restart this side is the initiator: another unreadable message changes nothing (rule a).
        rMesh.inject(ReceivedPacket(unreadable.type, unreadable.sender, PacketId(1002), 0, LinkId(1), unreadable.payload, 0))
        runCurrent()
        assertEquals(startedBefore + 1, responder.counters.value.handshakesStarted, "no second restart")
    }
}
