package com.yet1other.bit.mesh

import com.yet1other.bit.mesh.BroadcastSendTest.Companion.NOW
import com.yet1other.bit.mesh.BroadcastSendTest.Companion.counting
import com.yet1other.bit.mesh.wire.Announce
import com.yet1other.bit.mesh.wire.LiveMessage
import com.yet1other.bit.mesh.wire.SignedBroadcast
import com.yet1other.bit.transport.LinkId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** ADR-033: the announce sequence, pinned keys, the two caches, unknown signers. */
class AnnounceRulesTest {

    private val alex = FakeIdentity(1)
    private val me = FakeIdentity(2)

    /** One packet id source for every sender router of a test, so packet ids never repeat. */
    private val ids = counting()

    /** Frames [id] would send, one per payload (a fresh sender router: a restarted app). */
    private fun framesOf(id: FakeIdentity, vararg payloads: SignedBroadcast): List<ByteArray> {
        val links = FakeLinks(id.self)
        links.ready(1, me.self)
        val router = DefaultMeshRouter(id.self, links, CoroutineScope(Dispatchers.Unconfined), { 0L }, { NOW }, ids, id, FakeCrypto)
        return payloads.map { assertIs<BroadcastResult.Sent>(router.broadcast(it)); links.sent.last().bytes }
    }

    private class Receiver(val router: DefaultMeshRouter, val links: FakeLinks, val link: LinkId, val got: List<ReceivedBroadcast>)

    private fun TestScope.receiver(): Receiver {
        val links = FakeLinks(me.self)
        val link = links.ready(1, alex.self)
        val router = DefaultMeshRouter(me.self, links, backgroundScope, { 0L }, { NOW }, counting(), me, FakeCrypto)
        val got = mutableListOf<ReceivedBroadcast>()
        backgroundScope.launch { router.broadcasts.collect { got += it } }
        return Receiver(router, links, link, got)
    }

    private fun announce(id: FakeIdentity, nickname: String, seq: Long) = Announce(nickname, id.noiseStaticKey, id.signingKey, seq)
    private fun live(n: Int) = LiveMessage(ByteArray(16) { n.toByte() }, "m$n", null)

    @Test
    fun aHigherSequenceIsTakenEqualIsADuplicateAndLowerIsStale() = runTest(UnconfinedTestDispatcher()) {
        val r = receiver()
        val (seq5) = framesOf(alex, announce(alex, "Alex", 5))
        val (seq5again) = framesOf(alex, announce(alex, "Alex", 5)) // another packet id, same sequence
        val (seq4) = framesOf(alex, announce(alex, "Old name", 4))
        val (seq9, message) = framesOf(alex, announce(alex, "Alexandra", 9), live(1)) // after a restart

        r.links.deliver(r.link, seq5)
        r.links.deliver(r.link, seq5again)
        r.links.deliver(r.link, seq4)
        r.links.deliver(r.link, seq9)
        r.links.deliver(r.link, message)

        val counters = r.router.counters.value
        assertEquals(1, counters.broadcastDedupDrops)
        assertEquals(1, counters.staleAnnounceDrops)
        assertEquals(listOf(5L, 9L), r.got.filterIsInstance<ReceivedBroadcast.AnnounceReceived>().map { it.announce.announceSeq })
        assertEquals("Alexandra", assertIs<ReceivedBroadcast.LiveReceived>(r.got.last()).author.nickname)
    }

    @Test
    fun aReplayedOlderAnnounceDoesNotRollTheNicknameBack() = runTest(UnconfinedTestDispatcher()) {
        val r = receiver()
        val (old) = framesOf(alex, announce(alex, "Old name", 1))
        val (current, message) = framesOf(alex, announce(alex, "Alex", 2), live(1))

        r.links.deliver(r.link, current)
        r.links.deliver(r.link, old)
        r.links.deliver(r.link, message)

        assertEquals("Alex", assertIs<ReceivedBroadcast.LiveReceived>(r.got.last()).author.nickname)
        assertEquals(1, r.router.counters.value.staleAnnounceDrops)
    }
}
