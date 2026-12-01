package com.yet1other.bit.messaging.delivery

import com.yet1other.bit.messaging.MessageId
import com.yet1other.bit.protocol.SessionSendResult
import com.yet1other.bit.transport.LinkId
import com.yet1other.bit.transport.PeerId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DeliveryReducerTest {

    private val sam = PeerId(7)
    private val other = PeerId(8)
    private val linkA = LinkId(1)
    private val linkB = LinkId(2)
    private val reducer = DeliveryReducer()
    private fun id(n: Int) = MessageId(0, n.toLong())
    private fun sent(vararg packets: Long, link: LinkId = linkA, epoch: Int = 0) = SessionSendResult.Sent(packets.toList(), link, epoch)

    private class Run(val reducer: DeliveryReducer, var state: DeliveryState) {
        val effects = mutableListOf<DeliveryEffect>()
        fun on(vararg events: DeliveryEvent) = apply {
            events.forEach { e -> reducer.reduce(state, e).also { state = it.state; effects += it.effects } }
        }
        fun take() = effects.toList().also { effects.clear() }
        fun status(id: MessageId) = state.entries[id]?.status
    }

    private fun run() = Run(reducer, DeliveryState())

    /** Reachable, enqueued, transmitted on [linkA] as packet [packet] and out of the queue; effects cleared. */
    private fun written(n: Int = 1, packet: Long = 100L + n) = run().on(
        DeliveryEvent.Reachable(setOf(sam)),
        DeliveryEvent.Enqueued(id(n), sam),
        DeliveryEvent.Transmitted(id(n), sent(packet)),
        DeliveryEvent.Written(packet),
    ).also { it.take() }

    @Test
    fun enqueuedWithoutAPathIsQueued() {
        val r = run().on(DeliveryEvent.Enqueued(id(1), sam))

        assertEquals(DeliveryStatus.Queued, r.status(id(1)))
        assertEquals(listOf(DeliveryEffect.Persist(id(1), DeliveryStatus.Queued)), r.take())
    }

    @Test
    fun enqueuedWithAPathIsSendingAndTransmitted() {
        val r = run().on(DeliveryEvent.Reachable(setOf(sam)), DeliveryEvent.Enqueued(id(1), sam))

        assertEquals(DeliveryStatus.Sending, r.status(id(1)))
        assertTrue(DeliveryEffect.Transmit(id(1), sam) in r.take())
    }

    @Test
    fun writtenStaysSendingUntilTheHopAckThenSentThenDelivered() {
        val r = run().on(DeliveryEvent.Reachable(setOf(sam)), DeliveryEvent.Enqueued(id(1), sam)).also { it.take() }

        r.on(DeliveryEvent.Transmitted(id(1), sent(99)))
        assertEquals(DeliveryStatus.Sending, r.status(id(1)), "written is not Sent (ADR-028)")
        assertEquals(listOf(DeliveryEffect.Persist(id(1), DeliveryStatus.Sending, 99)), r.take(), "no timer while queued")

        r.on(DeliveryEvent.Written(99))
        assertEquals(listOf(DeliveryEffect.StartTimer(DeliveryTimer.HopAckTimeout(id(1)), 5_000)), r.take())

        r.on(DeliveryEvent.HopAcked(listOf(99)))
        assertEquals(DeliveryStatus.Sent, r.status(id(1)))
        assertEquals(
            listOf(
                DeliveryEffect.CancelTimer(DeliveryTimer.HopAckTimeout(id(1))),
                DeliveryEffect.Persist(id(1), DeliveryStatus.Sent),
                DeliveryEffect.StartTimer(DeliveryTimer.AckTimeout(id(1)), 30_000),
            ),
            r.take(),
        )

        r.on(DeliveryEvent.Acked(listOf(id(1)), from = sam))
        assertTrue(r.state.entries.isEmpty(), "Delivered is terminal")
        assertTrue(DeliveryEffect.Persist(id(1), DeliveryStatus.Delivered) in r.take())
    }

    @Test
    fun aFragmentedMessageIsSentOnlyWhenEveryPacketIsHopAcked() {
        val r = run().on(DeliveryEvent.Reachable(setOf(sam)), DeliveryEvent.Enqueued(id(1), sam))
        r.on(DeliveryEvent.Transmitted(id(1), sent(1, 2, 3))).take()

        r.on(DeliveryEvent.HopAcked(listOf(1, 3)))
        assertEquals(DeliveryStatus.Sending, r.status(id(1)))
        assertEquals(setOf(2L), r.state.entries.getValue(id(1)).unacked)

        r.on(DeliveryEvent.HopAcked(listOf(2)))
        assertEquals(DeliveryStatus.Sent, r.status(id(1)))
    }

    @Test
    fun aLinkDropRequeuesUnackedMessagesAtOnceAndKeepsHopAckedOnesSent() {
        val r = run().on(DeliveryEvent.Reachable(setOf(sam)))
        (1..3).forEach { r.on(DeliveryEvent.Enqueued(id(it), sam)) }
        r.on(
            DeliveryEvent.Transmitted(id(1), sent(11)),
            DeliveryEvent.Transmitted(id(2), sent(12)),
            DeliveryEvent.Transmitted(id(3), sent(13, link = linkB)),
            DeliveryEvent.HopAcked(listOf(11)),
        ).take()

        r.on(DeliveryEvent.LinkDropped(linkA))

        assertEquals(DeliveryStatus.Sent, r.status(id(1)), "the next phone has it")
        assertEquals(DeliveryStatus.Queued, r.status(id(2)), "requeued at once; it waits for reachability or 1 s")
        assertEquals(DeliveryStatus.Sending, r.status(id(3)), "another link")
        assertEquals(linkB, r.state.entries.getValue(id(3)).link)
        val effects = r.take()
        assertTrue(DeliveryEffect.Persist(id(2), DeliveryStatus.Queued) in effects)
        assertTrue(effects.none { it is DeliveryEffect.Transmit }, "not into a session that is about to close")
        assertTrue(DeliveryEffect.StartTimer(DeliveryTimer.Retry(id(2)), 1_000) in effects)
        assertTrue(DeliveryEffect.CancelTimer(DeliveryTimer.HopAckTimeout(id(2))) in effects)
        assertEquals(1, r.state.requeuedOnLinkDrop)

        r.on(DeliveryEvent.Timer(DeliveryTimer.Retry(id(2))))
        assertTrue(DeliveryEffect.Transmit(id(2), sam) in r.take(), "the peer is still reachable: sent after 1 s")
    }

    @Test
    fun aLinkDropWithoutAPathLeavesItQueued() {
        val r = written()
        r.on(DeliveryEvent.Reachable(emptySet()))
        assertEquals(DeliveryStatus.Sending, r.status(id(1)), "written: waits for the hop ack or the link drop")

        r.on(DeliveryEvent.LinkDropped(linkA))

        assertEquals(DeliveryStatus.Queued, r.status(id(1)))
        assertTrue(r.take().none { it is DeliveryEffect.Transmit })
    }

    @Test
    fun aNewSessionLeavesSentMessagesSent() {
        // ADR-028: a hop ack now comes after the recipient opened the packet, so Sent survives a session change.
        val r = written()
        r.on(DeliveryEvent.HopAcked(listOf(101))).take()

        r.on(DeliveryEvent.SessionEstablished(sam, epoch = 9))

        assertEquals(DeliveryStatus.Sent, r.status(id(1)))
        assertTrue(r.take().none { it is DeliveryEffect.Transmit })
    }

    @Test
    fun aNewSessionResealsOnlyAttemptsOfAnotherEpoch() {
        val r = run().on(DeliveryEvent.Reachable(setOf(sam)), DeliveryEvent.Enqueued(id(1), sam), DeliveryEvent.Enqueued(id(2), sam))
        r.on(
            DeliveryEvent.Transmitted(id(1), sent(7, epoch = 1)),
            DeliveryEvent.Transmitted(id(2), sent(8, epoch = 2)),
        ).take()

        r.on(DeliveryEvent.SessionEstablished(sam, epoch = 2))

        assertEquals(listOf(DeliveryEffect.Transmit(id(1), sam)), r.take().filterIsInstance<DeliveryEffect.Transmit>(), "only the epoch-1 attempt")
        r.on(DeliveryEvent.SessionEstablished(other, epoch = 5))
        assertTrue(r.take().isEmpty(), "another peer's session changes nothing")
    }

    @Test
    fun aHopAckOfAnotherEpochIsDroppedByItsField() {
        val r = run().on(DeliveryEvent.Reachable(setOf(sam)), DeliveryEvent.Enqueued(id(1), sam))
        r.on(DeliveryEvent.Transmitted(id(1), sent(7, epoch = 3))).take()

        r.on(DeliveryEvent.HopAcked(listOf(7), epoch = 4))
        assertEquals(DeliveryStatus.Sending, r.status(id(1)), "opened in another session: not this attempt")

        r.on(DeliveryEvent.HopAcked(listOf(7), epoch = 3))
        assertEquals(DeliveryStatus.Sent, r.status(id(1)))
    }

    @Test
    fun theTimerStartsWhenTheLastPacketLeavesTheQueue() {
        val r = run().on(DeliveryEvent.Reachable(setOf(sam)), DeliveryEvent.Enqueued(id(1), sam))
        r.on(DeliveryEvent.Transmitted(id(1), sent(1, 2, 3))).take()

        r.on(DeliveryEvent.Written(1), DeliveryEvent.Written(2))
        assertTrue(r.take().isEmpty(), "packet 3 is still queued behind other data")
        r.on(DeliveryEvent.Written(3))
        assertEquals(listOf(DeliveryEffect.StartTimer(DeliveryTimer.HopAckTimeout(id(1)), 5_000)), r.take())
    }

    @Test
    fun repeatedHopAckTimeoutsBackOffAndAHopAckResetsThem() {
        val r = written(packet = 1)
        r.on(DeliveryEvent.Timer(DeliveryTimer.HopAckTimeout(id(1))), DeliveryEvent.Transmitted(id(1), sent(2)), DeliveryEvent.Written(2))
        assertTrue(DeliveryEffect.StartTimer(DeliveryTimer.HopAckTimeout(id(1)), 10_000) in r.take())
        r.on(DeliveryEvent.Timer(DeliveryTimer.HopAckTimeout(id(1))), DeliveryEvent.Transmitted(id(1), sent(3)), DeliveryEvent.Written(3))
        assertTrue(DeliveryEffect.StartTimer(DeliveryTimer.HopAckTimeout(id(1)), 20_000) in r.take())
        r.on(DeliveryEvent.Timer(DeliveryTimer.HopAckTimeout(id(1))), DeliveryEvent.Transmitted(id(1), sent(4)), DeliveryEvent.Written(4))
        assertTrue(DeliveryEffect.StartTimer(DeliveryTimer.HopAckTimeout(id(1)), 20_000) in r.take(), "capped at 20 s")

        r.on(DeliveryEvent.HopAcked(listOf(4)))
        assertEquals(0, r.state.entries.getValue(id(1)).hopTimeouts)
    }

    @Test
    fun noHopAckIn5SecondsSendsAgain() {
        val r = written()

        r.on(DeliveryEvent.Timer(DeliveryTimer.HopAckTimeout(id(1))))

        assertEquals(DeliveryStatus.Sending, r.status(id(1)))
        assertTrue(DeliveryEffect.Transmit(id(1), sam) in r.take())
        assertEquals(1, r.state.hopAckTimeouts)
    }

    @Test
    fun aDeliveryAckBeforeTheHopAckDelivers() {
        val r = written()

        r.on(DeliveryEvent.Acked(listOf(id(1)), sam))

        assertTrue(r.state.entries.isEmpty())
        val effects = r.take()
        assertTrue(DeliveryEffect.CancelTimer(DeliveryTimer.HopAckTimeout(id(1))) in effects)
        assertTrue(DeliveryEffect.Persist(id(1), DeliveryStatus.Delivered) in effects)
    }

    @Test
    fun aLateHopAckForAnOlderAttemptDoesNothing() {
        val r = written(packet = 1)
        r.on(DeliveryEvent.Timer(DeliveryTimer.HopAckTimeout(id(1))), DeliveryEvent.Transmitted(id(1), sent(2))).take()

        r.on(DeliveryEvent.HopAcked(listOf(1)))

        assertEquals(DeliveryStatus.Sending, r.status(id(1)), "packet ids are per attempt")
        assertTrue(r.take().isEmpty())
    }

    @Test
    fun noAckIn30SecondsSendsAgainWhileThePathExists() {
        val r = written()
        r.on(DeliveryEvent.HopAcked(listOf(101))).take()

        r.on(DeliveryEvent.Timer(DeliveryTimer.AckTimeout(id(1))))

        assertEquals(DeliveryStatus.Sending, r.status(id(1)))
        assertTrue(DeliveryEffect.Transmit(id(1), sam) in r.take())
    }

    @Test
    fun aSentMessageWaitsForTheEndToEndTimeoutAfterALinkDrop() {
        val r = written()
        r.on(DeliveryEvent.HopAcked(listOf(101)), DeliveryEvent.LinkDropped(linkA), DeliveryEvent.Reachable(emptySet())).take()
        assertEquals(DeliveryStatus.Sent, r.status(id(1)), "the ack may still come")

        r.on(DeliveryEvent.Timer(DeliveryTimer.AckTimeout(id(1))))

        assertEquals(DeliveryStatus.Queued, r.status(id(1)))
        assertEquals(listOf(DeliveryEffect.Persist(id(1), DeliveryStatus.Queued)), r.take())
    }

    @Test
    fun aQueuedMessageGoesWhenThePeerBecomesReachable() {
        val r = run().on(DeliveryEvent.Enqueued(id(1), sam)).also { it.take() }

        r.on(DeliveryEvent.Reachable(setOf(other)))
        assertEquals(DeliveryStatus.Queued, r.status(id(1)), "another peer is not a path")

        r.on(DeliveryEvent.Reachable(setOf(other, sam)))
        assertEquals(DeliveryStatus.Sending, r.status(id(1)))
        assertTrue(DeliveryEffect.Transmit(id(1), sam) in r.take())
    }

    @Test
    fun noSessionOrNoRouteQueuesWithBackoffAndDoesNotSpin() {
        for (result in listOf(SessionSendResult.NoRoute, SessionSendResult.NoSession)) {
            val r = run().on(DeliveryEvent.Reachable(setOf(sam)), DeliveryEvent.Enqueued(id(1), sam)).also { it.take() }

            r.on(DeliveryEvent.Transmitted(id(1), result))

            assertEquals(DeliveryStatus.Queued, r.status(id(1)))
            val effects = r.take()
            assertTrue(DeliveryEffect.StartTimer(DeliveryTimer.Retry(id(1)), 5_000) in effects)
            assertTrue(effects.none { it is DeliveryEffect.Transmit }, "the stale reachability must not resend at once")

            r.on(DeliveryEvent.Timer(DeliveryTimer.Retry(id(1))))
            assertTrue(DeliveryEffect.Transmit(id(1), sam) in r.take(), "the backoff timer retries")
        }
    }

    @Test
    fun backpressureKeepsSendingAndRetriesAfterASecond() {
        val r = run().on(DeliveryEvent.Reachable(setOf(sam)), DeliveryEvent.Enqueued(id(1), sam)).also { it.take() }

        r.on(DeliveryEvent.Transmitted(id(1), SessionSendResult.Backpressure))
        assertEquals(DeliveryStatus.Sending, r.status(id(1)))
        assertEquals(listOf(DeliveryEffect.StartTimer(DeliveryTimer.Retry(id(1)), 1_000)), r.take())

        r.on(DeliveryEvent.Timer(DeliveryTimer.Retry(id(1))))
        assertEquals(listOf(DeliveryEffect.Transmit(id(1), sam)), r.take())
    }

    @Test
    fun theWindowCountsWrittenSentAndTransmittingMessagesPerPeer() {
        val r = run().on(DeliveryEvent.Reachable(setOf(sam)))
        (1..20).forEach { r.on(DeliveryEvent.Enqueued(id(it), sam)) }

        assertEquals(DeliveryLimits.WINDOW, r.take().count { it is DeliveryEffect.Transmit })
        assertTrue(r.state.entries.values.all { it.status == DeliveryStatus.Sending })

        r.on(DeliveryEvent.Transmitted(id(1), sent(1)), DeliveryEvent.HopAcked(listOf(1)))
        assertTrue(r.take().none { it is DeliveryEffect.Transmit }, "written and Sent still count")

        r.on(DeliveryEvent.Acked(listOf(id(1)), sam))
        assertEquals(listOf(DeliveryEffect.Transmit(id(17), sam)), r.take().filterIsInstance<DeliveryEffect.Transmit>())
    }

    @Test
    fun restoredEntriesResumeAfterARestart() {
        val r = run().on(
            DeliveryEvent.Restored(listOf(RestoredEntry(id(1), sam, sent = false), RestoredEntry(id(2), sam, sent = true))),
        )
        assertEquals(DeliveryStatus.Queued, r.status(id(1)), "unwritten or written without a hop ack: send again")
        assertEquals(DeliveryStatus.Sent, r.status(id(2)), "hop-acked before the restart: wait for the end-to-end ack")
        val effects = r.take()
        assertTrue(DeliveryEffect.StartTimer(DeliveryTimer.AckTimeout(id(2)), 30_000) in effects)
        assertTrue(DeliveryEffect.Persist(id(1), DeliveryStatus.Queued) in effects)

        r.on(DeliveryEvent.Reachable(setOf(sam)))
        assertEquals(listOf(DeliveryEffect.Transmit(id(1), sam)), r.take().filterIsInstance<DeliveryEffect.Transmit>())
    }

    @Test
    fun anAckFromAnotherPeerOrForAnUnknownIdChangesNothing() {
        val r = written()

        r.on(DeliveryEvent.Acked(listOf(id(1)), from = other), DeliveryEvent.Acked(listOf(id(5)), from = sam))

        assertEquals(DeliveryStatus.Sending, r.status(id(1)))
        assertTrue(r.take().isEmpty())
    }

    @Test
    fun anAckWhileASecondWriteIsOutDeliversAndTheLateResultIsIgnored() {
        val r = written()
        r.on(DeliveryEvent.Timer(DeliveryTimer.HopAckTimeout(id(1)))).take()

        r.on(DeliveryEvent.Acked(listOf(id(1)), sam), DeliveryEvent.Transmitted(id(1), sent(2)))

        assertTrue(r.state.entries.isEmpty())
        assertEquals(0, r.state.unexpectedEvents)
        assertEquals(1, r.take().count { it == DeliveryEffect.Persist(id(1), DeliveryStatus.Delivered) })
    }

    @Test
    fun aDuplicateEnqueueIsCountedNotApplied() {
        val r = run().on(DeliveryEvent.Enqueued(id(1), sam), DeliveryEvent.Enqueued(id(1), sam))

        assertEquals(1, r.state.unexpectedEvents)
        assertEquals(1, r.state.entries.size)
    }

    @Test
    fun replayGivesTheSameStateAndEffects() {
        val events = listOf(
            DeliveryEvent.Restored(listOf(RestoredEntry(id(9), sam, sent = true))),
            DeliveryEvent.Reachable(setOf(sam)), DeliveryEvent.Enqueued(id(1), sam),
            DeliveryEvent.Transmitted(id(1), sent(3)), DeliveryEvent.HopAcked(listOf(3)),
            DeliveryEvent.Timer(DeliveryTimer.AckTimeout(id(9))), DeliveryEvent.LinkDropped(linkA),
            DeliveryEvent.Acked(listOf(id(1)), sam),
        )
        val a = run().on(*events.toTypedArray())
        val b = run().on(*events.toTypedArray())

        assertEquals(a.state, b.state)
        assertEquals(a.take(), b.take())
    }
}
