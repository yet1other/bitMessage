package com.yet1other.bit.messaging.delivery

import com.yet1other.bit.messaging.MessageId
import com.yet1other.bit.messaging.session.SessionSendResult
import com.yet1other.bit.transport.PeerId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DeliveryReducerTest {

    private val sam = PeerId(7)
    private val other = PeerId(8)
    private val reducer = DeliveryReducer()
    private fun id(n: Int) = MessageId(0, n.toLong())

    private class Run(val reducer: DeliveryReducer, var state: DeliveryState) {
        val effects = mutableListOf<DeliveryEffect>()
        fun on(vararg events: DeliveryEvent) = apply {
            events.forEach { e -> reducer.reduce(state, e).also { state = it.state; effects += it.effects } }
        }
        fun take() = effects.toList().also { effects.clear() }
        fun status(id: MessageId) = state.entries[id]?.status
    }

    private fun run(available: Boolean = true) = Run(reducer, DeliveryState(sessionAvailable = available))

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
    fun sendingToSentToDelivered() {
        val r = run().on(DeliveryEvent.Reachable(setOf(sam)), DeliveryEvent.Enqueued(id(1), sam)).also { it.take() }

        r.on(DeliveryEvent.Transmitted(id(1), SessionSendResult.Sent(packetId = 99)))
        assertEquals(DeliveryStatus.Sent, r.status(id(1)))
        assertEquals(
            listOf(
                DeliveryEffect.Persist(id(1), DeliveryStatus.Sent, 99),
                DeliveryEffect.StartTimer(DeliveryTimer.AckTimeout(id(1)), 30_000),
            ),
            r.take(),
        )

        r.on(DeliveryEvent.Acked(listOf(id(1)), from = sam))
        assertTrue(r.state.entries.isEmpty(), "Delivered is terminal in M1")
        assertTrue(DeliveryEffect.Persist(id(1), DeliveryStatus.Delivered) in r.take())
    }

    @Test
    fun noAckIn30SecondsSendsAgainWhileThePathExists() {
        val r = run().on(DeliveryEvent.Reachable(setOf(sam)), DeliveryEvent.Enqueued(id(1), sam))
        r.on(DeliveryEvent.Transmitted(id(1), SessionSendResult.Sent(1))).take()

        r.on(DeliveryEvent.Timer(DeliveryTimer.AckTimeout(id(1))))

        assertEquals(DeliveryStatus.Sending, r.status(id(1)))
        assertTrue(DeliveryEffect.Transmit(id(1), sam) in r.take())
    }

    @Test
    fun noAckIn30SecondsWithoutAPathIsQueued() {
        val r = run().on(DeliveryEvent.Reachable(setOf(sam)), DeliveryEvent.Enqueued(id(1), sam))
        r.on(DeliveryEvent.Transmitted(id(1), SessionSendResult.Sent(1)), DeliveryEvent.Reachable(emptySet())).take()
        assertEquals(DeliveryStatus.Sent, r.status(id(1)), "a lost link does not undo Sent; the ack may still come")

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
    fun noRouteQueuesWithBackoffAndDoesNotSpin() {
        val r = run().on(DeliveryEvent.Reachable(setOf(sam)), DeliveryEvent.Enqueued(id(1), sam)).also { it.take() }

        r.on(DeliveryEvent.Transmitted(id(1), SessionSendResult.NoRoute))

        assertEquals(DeliveryStatus.Queued, r.status(id(1)))
        val effects = r.take()
        assertTrue(DeliveryEffect.StartTimer(DeliveryTimer.Retry(id(1)), 5_000) in effects)
        assertTrue(effects.none { it is DeliveryEffect.Transmit }, "the stale reachability must not resend at once")

        r.on(DeliveryEvent.Timer(DeliveryTimer.Retry(id(1))))
        assertTrue(DeliveryEffect.Transmit(id(1), sam) in r.take(), "the backoff timer retries")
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
    fun theWindowLimitsMessagesInFlightPerPeer() {
        val r = run().on(DeliveryEvent.Reachable(setOf(sam)))
        (1..20).forEach { r.on(DeliveryEvent.Enqueued(id(it), sam)) }

        assertEquals(DeliveryLimits.WINDOW, r.take().count { it is DeliveryEffect.Transmit })
        assertTrue(r.state.entries.values.all { it.status == DeliveryStatus.Sending })

        r.on(DeliveryEvent.Transmitted(id(1), SessionSendResult.Sent(1)), DeliveryEvent.Acked(listOf(id(1)), sam))
        assertEquals(listOf(DeliveryEffect.Transmit(id(17), sam)), r.take().filterIsInstance<DeliveryEffect.Transmit>())
    }

    @Test
    fun withoutASessionLayerEverythingStaysQueued() {
        val r = run(available = false).on(DeliveryEvent.Reachable(setOf(sam)), DeliveryEvent.Enqueued(id(1), sam))

        assertEquals(DeliveryStatus.Queued, r.status(id(1)))
        assertTrue(r.take().none { it is DeliveryEffect.Transmit })
    }

    @Test
    fun restoredEntriesResumeAfterARestart() {
        val r = run().on(
            DeliveryEvent.Restored(
                listOf(RestoredEntry(id(1), sam, inFlight = false), RestoredEntry(id(2), sam, inFlight = true)),
            ),
        )
        assertEquals(DeliveryStatus.Queued, r.status(id(1)))
        assertEquals(DeliveryStatus.Sent, r.status(id(2)), "written before the restart: wait for its ack")
        assertTrue(DeliveryEffect.StartTimer(DeliveryTimer.AckTimeout(id(2)), 30_000) in r.take())

        r.on(DeliveryEvent.Reachable(setOf(sam)))
        assertEquals(listOf(DeliveryEffect.Transmit(id(1), sam)), r.take().filterIsInstance<DeliveryEffect.Transmit>())
    }

    @Test
    fun anAckFromAnotherPeerOrForAnUnknownIdChangesNothing() {
        val r = run().on(DeliveryEvent.Reachable(setOf(sam)), DeliveryEvent.Enqueued(id(1), sam))
        r.on(DeliveryEvent.Transmitted(id(1), SessionSendResult.Sent(1))).take()

        r.on(DeliveryEvent.Acked(listOf(id(1)), from = other), DeliveryEvent.Acked(listOf(id(5)), from = sam))

        assertEquals(DeliveryStatus.Sent, r.status(id(1)))
        assertTrue(r.take().isEmpty())
    }

    @Test
    fun anAckWhileASecondWriteIsOutDeliversAndTheLateResultIsIgnored() {
        val r = run().on(DeliveryEvent.Reachable(setOf(sam)), DeliveryEvent.Enqueued(id(1), sam))
        r.on(DeliveryEvent.Transmitted(id(1), SessionSendResult.Sent(1)), DeliveryEvent.Timer(DeliveryTimer.AckTimeout(id(1)))).take()

        r.on(DeliveryEvent.Acked(listOf(id(1)), sam), DeliveryEvent.Transmitted(id(1), SessionSendResult.Sent(2)))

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
            DeliveryEvent.Restored(listOf(RestoredEntry(id(9), sam, inFlight = true))),
            DeliveryEvent.Reachable(setOf(sam)), DeliveryEvent.Enqueued(id(1), sam),
            DeliveryEvent.Transmitted(id(1), SessionSendResult.Sent(3)), DeliveryEvent.Timer(DeliveryTimer.AckTimeout(id(9))),
            DeliveryEvent.Acked(listOf(id(1)), sam),
        )
        val a = run().on(*events.toTypedArray())
        val b = run().on(*events.toTypedArray())

        assertEquals(a.state, b.state)
        assertEquals(a.take(), b.take())
    }
}
