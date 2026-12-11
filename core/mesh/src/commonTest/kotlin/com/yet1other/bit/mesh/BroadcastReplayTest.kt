package com.yet1other.bit.mesh

import com.yet1other.bit.mesh.BroadcastSendTest.Companion.NOW
import com.yet1other.bit.mesh.BroadcastSendTest.Companion.counting
import com.yet1other.bit.mesh.wire.Announce
import com.yet1other.bit.mesh.wire.LiveMessage
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/**
 * Review 1.2, finding 1: a broadcast has no Noise replay window behind it, so the seen-set alone must refuse a
 * replay for as long as the packet's timestamp is inside the ±15 min clock window, whatever else is received.
 */
class BroadcastReplayTest {

    private val alex = FakeIdentity(1)
    private val me = FakeIdentity(2)
    private val mallory = FakeIdentity(3)

    /** Both clocks of the receiver, moved together by the test. */
    private var mono = 0L
    private var wall = NOW

    private fun frames(id: FakeIdentity, sentAt: Long, vararg payloads: com.yet1other.bit.mesh.wire.SignedBroadcast): List<ByteArray> {
        val links = FakeLinks(id.self)
        links.ready(1, me.self)
        val router = DefaultMeshRouter(id.self, links, kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined), { 0L }, { sentAt }, counting(), id, FakeCrypto, FakeGate())
        return payloads.map { assertIs<BroadcastResult.Sent>(router.broadcast(it)); links.sent.last().bytes }
    }

    private fun announce(id: FakeIdentity) = Announce("x", id.noiseStaticKey, id.signingKey, 1)
    private fun live(n: Int) = LiveMessage(ByteArray(16) { i -> if (i < 4) (n ushr (24 - 8 * i)).toByte() else 0 }, "m$n", null)

    @Test
    fun aBroadcastStampedAheadOfUsIsStillADuplicateAfter15MinutesOfMonotonicTime() = runTest(UnconfinedTestDispatcher()) {
        val ahead = NOW + 14 * 60_000L // the sender's clock is 14 min fast: inside the window
        val (announce, message) = frames(alex, ahead, announce(alex), live(1))
        val links = FakeLinks(me.self)
        val link = links.ready(1, alex.self)
        val router = DefaultMeshRouter(me.self, links, backgroundScope, { mono }, { wall }, counting(), me, FakeCrypto, FakeGate())
        val got = mutableListOf<ReceivedBroadcast>()
        backgroundScope.launch { router.broadcasts.collect { got += it } }

        links.deliver(link, announce)
        links.deliver(link, message)
        mono += 15 * 60_000L
        wall += 15 * 60_000L
        links.deliver(link, message) // replayed: its timestamp is 1 min old, still inside the window

        assertEquals(1, got.count { it is ReceivedBroadcast.LiveReceived })
        assertEquals(1, router.counters.value.broadcastDedupDrops)
    }

    @Test
    fun aBroadcastJustOutsideTheWindowIsAClockSkewDrop() = runTest(UnconfinedTestDispatcher()) {
        val window = 15 * 60_000L
        val (late) = frames(alex, NOW - window - 1, announce(alex))
        val (early) = frames(alex, NOW + window + 1, announce(alex))
        val (edge) = frames(alex, NOW + window, announce(alex))
        val links = FakeLinks(me.self)
        val link = links.ready(1, alex.self)
        val router = DefaultMeshRouter(me.self, links, backgroundScope, { mono }, { wall }, counting(), me, FakeCrypto, FakeGate())

        links.deliver(link, late)
        links.deliver(link, early)
        links.deliver(link, edge)

        assertEquals(2, router.counters.value.clockSkewDrops)
        assertEquals(1, router.counters.value.packetsIn, "exactly 15 min is inside")
    }

    @Test
    fun oneSenderFloodingSignedBroadcastsCannotFlushAnotherSendersEntry() = runTest(UnconfinedTestDispatcher()) {
        val (alexAnnounce, alexLive) = frames(alex, NOW, announce(alex), live(1))
        val flood = frames(mallory, NOW, announce(mallory), *Array(16_384) { live(it + 2) })
        val links = FakeLinks(me.self)
        val link = links.ready(1, alex.self)
        val router = DefaultMeshRouter(me.self, links, backgroundScope, { mono }, { wall }, counting(), me, FakeCrypto, FakeGate())
        val got = mutableListOf<ReceivedBroadcast>()
        backgroundScope.launch { router.broadcasts.collect { if (it.sender == alex.self) got += it } }

        links.deliver(link, alexAnnounce)
        links.deliver(link, alexLive)
        for (frame in flood) links.deliver(link, frame)
        links.deliver(link, alexLive) // replayed after the flood

        assertEquals(1, got.count { it is ReceivedBroadcast.LiveReceived })
        assertEquals(16_384 + 1 - 1_024, router.counters.value.broadcastBudgetDrops, "Mallory past her budget")
    }
}
