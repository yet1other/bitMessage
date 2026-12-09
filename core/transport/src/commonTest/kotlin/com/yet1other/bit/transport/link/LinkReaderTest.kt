package com.yet1other.bit.transport.link

import com.yet1other.bit.common.state.MonotonicClock
import com.yet1other.bit.common.state.RandomBytes
import com.yet1other.bit.transport.Channel
import com.yet1other.bit.transport.PeerId
import com.yet1other.bit.transport.frame.CloseReason
import com.yet1other.bit.transport.frame.ControlFrame
import com.yet1other.bit.transport.frame.Segments
import com.yet1other.bit.transport.radio.BleRadio
import com.yet1other.bit.transport.radio.RadioDeviceRef
import com.yet1other.bit.transport.radio.RadioEvent
import com.yet1other.bit.transport.radio.WriteResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.channels.Channel as KChannel

/**
 * The link manager's reader (one per radio ref) over a radio the test scripts frame by frame. Its `disconnect`
 * does nothing, so a reader lives on until the test sends the radio's `Disconnected`.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LinkReaderTest {

    private val remote = RadioDeviceRef.Remote("remote")
    private val session = RadioDeviceRef.Session("session")

    private class ScriptedRadio : BleRadio {
        val channel = KChannel<RadioEvent>(KChannel.UNLIMITED)
        override val events: Flow<RadioEvent> = channel.receiveAsFlow()
        override fun startScan() = Unit
        override fun stopScan() = Unit
        override fun startAdvertising() = Unit
        override fun stopAdvertising() = Unit
        override fun connect(ref: RadioDeviceRef.Remote) = Unit
        override fun disconnect(ref: RadioDeviceRef) = Unit
        override suspend fun write(ref: RadioDeviceRef, segment: ByteArray) = WriteResult.Sent
    }

    private class Phone(private val test: TestScope) {
        private val radio = ScriptedRadio()
        private val seq = HashMap<RadioDeviceRef, Int>()
        val links = DefaultLinkManager(SELF, radio, test.backgroundScope, MonotonicClock { test.currentTime }, RandomBytes { ByteArray(it) { 0x40 } })

        init {
            test.runCurrent()
            links.start()
            on(0, RadioEvent.AdapterChanged(true))
        }

        fun on(timeMs: Long, vararg events: RadioEvent) {
            test.advanceTimeBy(timeMs - test.currentTime)
            events.forEach { radio.channel.trySend(it) }
            test.runCurrent()
        }

        /** The neighbor's frames on [ref], back to back, at [timeMs]. */
        fun frames(timeMs: Long, ref: RadioDeviceRef, vararg frames: Pair<Channel, ByteArray>) = on(
            timeMs,
            *frames.flatMap { (channel, bytes) ->
                val start = seq[ref] ?: 0
                Segments.split(channel, bytes, 100, start).also { seq[ref] = (start + it.size) and 0x3F }
            }.map { RadioEvent.SegmentReceived(ref, it) }.toTypedArray(),
        )

        fun phase(ref: RadioDeviceRef) = links.state.value.linkFor(ref)?.phase
    }

    private fun hello(nonce: Int) =
        Channel.Control to ControlFrame.encode(ControlFrame.Hello(1, 1, NEIGHBOR, ByteArray(ControlFrame.NONCE_SIZE) { nonce.toByte() }, 0, 2048))

    private fun mesh() = Channel.Mesh to ByteArray(40) { 7 }

    // --- review R4, finding 2 ---------------------------------------------------------------------------------

    @Test
    fun aNewLinkOnTheSameRefDoesNotWaitBehindAHelloAlreadyUsed() = runTest {
        val phone = Phone(this)
        phone.on(1_000, RadioEvent.PeripheralReady(session, 100))
        phone.frames(1_100, session, hello(1))
        phone.frames(1_200, session, mesh()) // traffic on the Ready link
        assertEquals(LinkPhase.Ready, phone.phase(session))

        // The link machine drops the link on its own: no radio Disconnected, so the reader stays.
        phone.links.offer(LinkEvent.Disconnected(session))
        phone.on(2_000)
        assertEquals(null, phone.phase(session))

        // A new link on the same ref; the neighbor still counts its old one Ready: a mesh frame, then its HELLO.
        phone.on(3_000, RadioEvent.PeripheralReady(session, 100))
        phone.frames(3_100, session, mesh(), hello(2))
        phone.on(4_100)

        // Before: the HELLO of the first link still counted, so the mesh frame waited 5 s with the new HELLO behind
        // it, and our hello timeout ended the new link first (the V2 D6 stall).
        assertEquals(LinkPhase.Ready, phone.phase(session), "no Ready link 1 s after the neighbor's HELLO")
    }

    // --- review R4, finding 3 ---------------------------------------------------------------------------------

    @Test
    fun framesBehindARefusedHelloDoNotWait() = runTest {
        val phone = Phone(this)
        // Our central link to the neighbor. We have the lower PeerId, so this link wins every duplicate tie-break.
        phone.on(0, RadioEvent.Discovered(remote))
        phone.on(100, RadioEvent.CentralConnected(remote), RadioEvent.CentralReady(remote, 100))
        phone.frames(200, remote, hello(1))
        assertEquals(LinkPhase.Ready, phone.phase(remote))

        // The neighbor connects to us as well: its HELLO loses the tie-break, and our side closes that link.
        phone.on(1_000, RadioEvent.PeripheralReady(session, 100))
        phone.frames(1_100, session, hello(2))
        assertEquals(null, phone.phase(session), "the duplicate link is closed")
        val unexpected = phone.links.state.value.unexpectedEvents

        // Its mesh frames and its LINK_CLOSE were already on the way.
        phone.frames(1_200, session, mesh(), mesh(), mesh(), Channel.Control to ControlFrame.encode(ControlFrame.Close(CloseReason.Duplicate)))
        phone.on(2_200)

        // The LINK_CLOSE reaches the link machine (a close for a link already gone counts as unexpected). Before,
        // each mesh frame waited 5 s for a Ready that never came, so the LINK_CLOSE came 15 s late.
        assertEquals(unexpected + 1, phone.links.state.value.unexpectedEvents, "the LINK_CLOSE did not reach the link machine in 1 s")
        assertEquals(LinkPhase.Ready, phone.phase(remote))
    }

    private companion object {
        val SELF = PeerId(1)
        val NEIGHBOR = PeerId(2)
    }
}
