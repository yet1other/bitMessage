package com.yet1other.bit.messaging.delivery

import com.yet1other.bit.common.state.Next
import com.yet1other.bit.common.state.Reducer
import com.yet1other.bit.messaging.MessageId
import com.yet1other.bit.messaging.session.SessionSendResult
import com.yet1other.bit.transport.PeerId

/**
 * Delivery status of one outgoing message (architecture §4.3), M1 states. Read, Failed (expiry) and
 * Cancelled come with the Outbox milestone (M4).
 *
 *  - Queued: no path (peer not reachable, no session layer), waits for reachability or the retry timer.
 *  - Sending: a path exists; the message is being written or waits for a slot in the per-peer window.
 *  - Sent: written to a link, waits for DELIVERY_ACK (30 s, then back to Sending or Queued).
 *  - Delivered: acked; terminal here, the entry leaves the state (the database keeps the row).
 */
enum class DeliveryStatus { Queued, Sending, Sent, Delivered }

data class Delivery(
    val id: MessageId,
    val to: PeerId,
    val status: DeliveryStatus,
    /** A Transmit effect is out and its result has not come back. */
    val transmitting: Boolean = false,
    /** Backpressure: wait for the short retry timer before the next transmit. */
    val held: Boolean = false,
    val attempts: Int = 0,
)

data class DeliveryState(
    /** Insertion order = enqueue order, so the window sends the oldest first. */
    val entries: Map<MessageId, Delivery> = emptyMap(),
    val reachable: Set<PeerId> = emptySet(),
    val sessionAvailable: Boolean = true,
    val unexpectedEvents: Long = 0,
)

class RestoredEntry(val id: MessageId, val to: PeerId, val inFlight: Boolean)

sealed interface DeliveryTimer {
    data class AckTimeout(val id: MessageId) : DeliveryTimer
    data class Retry(val id: MessageId) : DeliveryTimer
}

sealed interface DeliveryEvent {
    /** Open Outbox entries at start (architecture §8.3: nothing else survives a restart). */
    class Restored(val entries: List<RestoredEntry>) : DeliveryEvent

    /** The message and its Outbox entry are committed. */
    data class Enqueued(val id: MessageId, val to: PeerId) : DeliveryEvent
    data class Reachable(val peers: Set<PeerId>) : DeliveryEvent
    data class Transmitted(val id: MessageId, val result: SessionSendResult) : DeliveryEvent
    data class Acked(val ids: List<MessageId>, val from: PeerId) : DeliveryEvent
    data class Timer(val timer: DeliveryTimer) : DeliveryEvent
}

sealed interface DeliveryEffect {
    data class Transmit(val id: MessageId, val to: PeerId) : DeliveryEffect

    /** One database transaction: Outbox state + message status (Sent carries the packet id). */
    data class Persist(val id: MessageId, val status: DeliveryStatus, val packetId: Long? = null) : DeliveryEffect
    data class StartTimer(val timer: DeliveryTimer, val delayMs: Long) : DeliveryEffect
    data class CancelTimer(val timer: DeliveryTimer) : DeliveryEffect
}

object DeliveryLimits {
    /** Messages written and not yet acked (or being written) per peer. */
    const val WINDOW = 16
    const val ACK_TIMEOUT_MS = 30_000L
    const val BACKPRESSURE_RETRY_MS = 1_000L

    /** Architecture §8.2: 5 s, 15 s, 60 s, then 5 min. */
    fun retryMs(attempts: Int): Long = when (attempts) {
        0, 1 -> 5_000L
        2 -> 15_000L
        3 -> 60_000L
        else -> 300_000L
    }
}

class DeliveryReducer : Reducer<DeliveryState, DeliveryEvent, DeliveryEffect> {

    override fun reduce(state: DeliveryState, event: DeliveryEvent): Next<DeliveryState, DeliveryEffect> {
        val effects = mutableListOf<DeliveryEffect>()
        val next = when (event) {
            is DeliveryEvent.Restored -> restored(state, event, effects)
            is DeliveryEvent.Enqueued -> enqueued(state, event, effects)
            is DeliveryEvent.Reachable -> reachable(state, event, effects)
            is DeliveryEvent.Transmitted -> transmitted(state, event, effects)
            is DeliveryEvent.Acked -> acked(state, event, effects)
            is DeliveryEvent.Timer -> timer(state, event.timer, effects)
        } ?: return Next(state.copy(unexpectedEvents = state.unexpectedEvents + 1))
        return Next(next, effects)
    }

    private fun restored(state: DeliveryState, event: DeliveryEvent.Restored, effects: MutableList<DeliveryEffect>): DeliveryState? {
        var next = state
        for (entry in event.entries) {
            if (entry.id in next.entries) continue
            next = if (entry.inFlight) {
                // Written before the restart, ack unknown: wait for it, as after any write.
                effects += DeliveryEffect.StartTimer(DeliveryTimer.AckTimeout(entry.id), DeliveryLimits.ACK_TIMEOUT_MS)
                next.put(Delivery(entry.id, entry.to, DeliveryStatus.Sent, attempts = 1))
            } else {
                next.put(Delivery(entry.id, entry.to, DeliveryStatus.Queued))
            }
        }
        return next.peers().fold(next) { s, peer -> settle(s, peer, effects) }
    }

    private fun enqueued(state: DeliveryState, event: DeliveryEvent.Enqueued, effects: MutableList<DeliveryEffect>): DeliveryState? {
        if (event.id in state.entries) return null
        val added = state.put(Delivery(event.id, event.to, DeliveryStatus.Queued))
        val settled = settle(added, event.to, effects)
        // The enqueue transaction already wrote a status; write the settled one if it differs from Queued.
        if (settled.entries.getValue(event.id).status == DeliveryStatus.Queued) {
            effects += DeliveryEffect.Persist(event.id, DeliveryStatus.Queued)
        }
        return settled
    }

    private fun reachable(state: DeliveryState, event: DeliveryEvent.Reachable, effects: MutableList<DeliveryEffect>): DeliveryState {
        val changed = (state.reachable - event.peers) + (event.peers - state.reachable)
        val next = state.copy(reachable = event.peers)
        return changed.fold(next) { s, peer -> settle(s, peer, effects, releaseHeld = true) }
    }

    private fun transmitted(state: DeliveryState, event: DeliveryEvent.Transmitted, effects: MutableList<DeliveryEffect>): DeliveryState? {
        val entry = state.entries[event.id]
        if (entry == null) return state // acked while the write was out: nothing left to do
        if (!entry.transmitting) return null
        val next = when (val result = event.result) {
            is SessionSendResult.Sent -> {
                effects += DeliveryEffect.Persist(entry.id, DeliveryStatus.Sent, result.packetId)
                effects += DeliveryEffect.StartTimer(DeliveryTimer.AckTimeout(entry.id), DeliveryLimits.ACK_TIMEOUT_MS)
                state.put(entry.copy(status = DeliveryStatus.Sent, transmitting = false, attempts = entry.attempts + 1))
            }
            SessionSendResult.Backpressure -> {
                effects += DeliveryEffect.StartTimer(DeliveryTimer.Retry(entry.id), DeliveryLimits.BACKPRESSURE_RETRY_MS)
                state.put(entry.copy(transmitting = false, held = true))
            }
            SessionSendResult.NoRoute, SessionSendResult.Unavailable -> {
                effects += DeliveryEffect.Persist(entry.id, DeliveryStatus.Queued)
                effects += DeliveryEffect.StartTimer(DeliveryTimer.Retry(entry.id), DeliveryLimits.retryMs(entry.attempts))
                state.put(entry.copy(status = DeliveryStatus.Queued, transmitting = false, held = true))
            }
        }
        return settle(next, entry.to, effects)
    }

    private fun acked(state: DeliveryState, event: DeliveryEvent.Acked, effects: MutableList<DeliveryEffect>): DeliveryState {
        var next = state
        for (id in event.ids) {
            val entry = next.entries[id] ?: continue // a duplicate ack, or an ack for a message we never had
            if (entry.to != event.from) continue
            effects += DeliveryEffect.CancelTimer(DeliveryTimer.AckTimeout(id))
            effects += DeliveryEffect.CancelTimer(DeliveryTimer.Retry(id))
            effects += DeliveryEffect.Persist(id, DeliveryStatus.Delivered)
            next = next.copy(entries = next.entries - id)
        }
        return settle(next, event.from, effects)
    }

    private fun timer(state: DeliveryState, timer: DeliveryTimer, effects: MutableList<DeliveryEffect>): DeliveryState {
        return when (timer) {
            is DeliveryTimer.AckTimeout -> {
                val entry = state.entries[timer.id]?.takeIf { it.status == DeliveryStatus.Sent } ?: return state
                // Sent → Queued (no ack in 30 s); settle moves it on to Sending at once when a path exists.
                effects += DeliveryEffect.Persist(entry.id, DeliveryStatus.Queued)
                settle(state.put(entry.copy(status = DeliveryStatus.Queued)), entry.to, effects)
            }
            is DeliveryTimer.Retry -> {
                val entry = state.entries[timer.id] ?: return state
                settle(state.put(entry.copy(held = false)), entry.to, effects)
            }
        }
    }

    /**
     * Brings every entry for [peer] in line with reachability: with a path, Queued becomes Sending and the
     * oldest go out up to the window; without one, Sending that is not being written becomes Queued.
     * A held entry (it just failed) waits for its retry timer unless [releaseHeld] (reachability changed),
     * so a NoRoute that races a link loss cannot spin.
     */
    private fun settle(
        state: DeliveryState,
        peer: PeerId,
        effects: MutableList<DeliveryEffect>,
        releaseHeld: Boolean = false,
    ): DeliveryState {
        val path = peer in state.reachable && state.sessionAvailable
        var next = state
        var window = state.entries.values.count {
            it.to == peer && (it.status == DeliveryStatus.Sent || it.transmitting)
        }
        for (entry in state.entries.values) {
            if (entry.to != peer || entry.transmitting || entry.status == DeliveryStatus.Sent) continue
            if (!path) {
                if (entry.status == DeliveryStatus.Sending) {
                    effects += DeliveryEffect.Persist(entry.id, DeliveryStatus.Queued)
                    next = next.put(entry.copy(status = DeliveryStatus.Queued))
                }
                continue
            }
            if (entry.held && !releaseHeld) continue
            var updated = entry
            if (entry.status == DeliveryStatus.Queued) {
                effects += DeliveryEffect.CancelTimer(DeliveryTimer.Retry(entry.id))
                effects += DeliveryEffect.Persist(entry.id, DeliveryStatus.Sending)
                updated = updated.copy(status = DeliveryStatus.Sending)
            }
            updated = updated.copy(held = false)
            if (window < DeliveryLimits.WINDOW) {
                effects += DeliveryEffect.Transmit(entry.id, entry.to)
                updated = updated.copy(transmitting = true)
                window++
            }
            next = next.put(updated)
        }
        return next
    }

    private fun DeliveryState.put(entry: Delivery) = copy(entries = entries + (entry.id to entry))

    private fun DeliveryState.peers(): Set<PeerId> = entries.values.map { it.to }.toSet()
}
