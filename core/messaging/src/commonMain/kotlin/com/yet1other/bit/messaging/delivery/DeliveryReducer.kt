package com.yet1other.bit.messaging.delivery

import com.yet1other.bit.common.state.Next
import com.yet1other.bit.common.state.Reducer
import com.yet1other.bit.messaging.MessageId
import com.yet1other.bit.protocol.SessionSendResult
import com.yet1other.bit.transport.LinkId
import com.yet1other.bit.transport.PeerId

/**
 * Delivery status of one outgoing message (architecture §4.3 with the hop ack of ADR-028). Read, Failed
 * (expiry) and Cancelled come with the Outbox milestone (M4).
 *
 *  - Queued: no path (no Established session with the peer), waits for reachability or the retry timer.
 *  - Sending: a path exists; being written, waiting for a slot in the window, or written and waiting for the
 *    hop ack ([Delivery.link] set). A link drop or 5 s without a hop ack sends it back to Queued at once.
 *  - Sent: the next phone has it (hop ack); waits for DELIVERY_ACK, 30 s, then back to Queued. A link drop
 *    does not move it.
 *  - Delivered: acked end to end; terminal here, the entry leaves the state (the database keeps the row).
 */
enum class DeliveryStatus { Queued, Sending, Sent, Delivered }

data class Delivery(
    val id: MessageId,
    val to: PeerId,
    val status: DeliveryStatus,
    /** A Transmit effect is out and its result has not come back. */
    val transmitting: Boolean = false,
    /** It just failed: wait for the retry timer (or a reachability change) before the next transmit. */
    val held: Boolean = false,
    val attempts: Int = 0,
    /** The written attempt: the link it went out on and its packets still without a hop ack. */
    val link: LinkId? = null,
    val unacked: Set<Long> = emptySet(),
    /** Packets of the attempt still in our link queue; the hop-ack timer starts when this is empty. */
    val unwritten: Set<Long> = emptySet(),
    /** Hop-ack timeouts in a row (backoff, ADR-028); a hop ack resets it. */
    val hopTimeouts: Int = 0,
) {
    val written: Boolean get() = status == DeliveryStatus.Sending && link != null
}

data class DeliveryState(
    /** Insertion order = enqueue order, so the window sends the oldest first. */
    val entries: Map<MessageId, Delivery> = emptyMap(),
    val reachable: Set<PeerId> = emptySet(),
    val unexpectedEvents: Long = 0,
    val requeuedOnLinkDrop: Long = 0,
    val hopAckTimeouts: Long = 0,
)

/** An open Outbox entry at start: [sent] = the message had its hop ack (status SENT) before the restart. */
class RestoredEntry(val id: MessageId, val to: PeerId, val sent: Boolean)

sealed interface DeliveryTimer {
    data class HopAckTimeout(val id: MessageId) : DeliveryTimer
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

    /** LINK_ACK: the next hop has these packets (ADR-028). */
    data class HopAcked(val packetIds: List<Long>) : DeliveryEvent

    /** A packet's frame left our link queue: time spent queued never counts toward the hop-ack timeout. */
    data class Written(val packetId: Long) : DeliveryEvent

    /** A Ready link is gone: its written, unacked attempts go back to Queued at once (ADR-028). */
    data class LinkDropped(val link: LinkId) : DeliveryEvent

    /**
     * A new Noise session with [peer] is Established. Its Sent messages were hop-acked, but the hop ack comes
     * before the receiver opens a packet, so with a session change on the way they may never have been opened;
     * written ones were sealed with the old keys. Both go back to Queued and are sent in the new session (the
     * receiver dedups by message id).
     */
    data class SessionEstablished(val peer: PeerId) : DeliveryEvent
    data class Acked(val ids: List<MessageId>, val from: PeerId) : DeliveryEvent
    data class Timer(val timer: DeliveryTimer) : DeliveryEvent
}

sealed interface DeliveryEffect {
    data class Transmit(val id: MessageId, val to: PeerId) : DeliveryEffect

    /**
     * One database transaction: Outbox state + message status. Sending with [packetId] = written (Outbox
     * IN_FLIGHT); Sent = hop-acked; Delivered = end-to-end acked.
     */
    data class Persist(val id: MessageId, val status: DeliveryStatus, val packetId: Long? = null) : DeliveryEffect
    data class StartTimer(val timer: DeliveryTimer, val delayMs: Long) : DeliveryEffect
    data class CancelTimer(val timer: DeliveryTimer) : DeliveryEffect
}

object DeliveryLimits {
    /** Messages written and not yet acked end to end (or being written) per peer. */
    const val WINDOW = 16
    const val HOP_ACK_TIMEOUT_MS = 5_000L

    /** 5 s, then 10 s, then 20 s for a message whose hop ack keeps not coming (ADR-028). */
    fun hopAckTimeoutMs(timeouts: Int): Long = HOP_ACK_TIMEOUT_MS shl timeouts.coerceAtMost(2)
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
            is DeliveryEvent.HopAcked -> hopAcked(state, event, effects)
            is DeliveryEvent.Written -> written(state, event, effects)
            is DeliveryEvent.LinkDropped -> linkDropped(state, event, effects)
            is DeliveryEvent.SessionEstablished -> sessionEstablished(state, event, effects)
            is DeliveryEvent.Acked -> acked(state, event, effects)
            is DeliveryEvent.Timer -> timer(state, event.timer, effects)
        } ?: return Next(state.copy(unexpectedEvents = state.unexpectedEvents + 1))
        return Next(next, effects)
    }

    private fun restored(state: DeliveryState, event: DeliveryEvent.Restored, effects: MutableList<DeliveryEffect>): DeliveryState? {
        var next = state
        for (entry in event.entries) {
            if (entry.id in next.entries) continue
            next = if (entry.sent) {
                // Hop-acked before the restart: the next phone has it; restart the end-to-end ack timer (ADR-028).
                effects += DeliveryEffect.StartTimer(DeliveryTimer.AckTimeout(entry.id), DeliveryLimits.ACK_TIMEOUT_MS)
                next.put(Delivery(entry.id, entry.to, DeliveryStatus.Sent, attempts = 1))
            } else {
                // Not written, or written without a hop ack: send again (the receiver dedups by message id).
                effects += DeliveryEffect.Persist(entry.id, DeliveryStatus.Queued)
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
        val entry = state.entries[event.id] ?: return state // acked while the write was out: nothing left to do
        if (!entry.transmitting) return null
        val next = when (val result = event.result) {
            is SessionSendResult.Sent -> {
                // The hop-ack timer starts when the frames leave our queue (Written), not now.
                effects += DeliveryEffect.Persist(entry.id, DeliveryStatus.Sending, result.packetIds.first())
                state.put(
                    entry.copy(
                        transmitting = false,
                        attempts = entry.attempts + 1,
                        link = result.link,
                        unacked = result.packetIds.toSet(),
                        unwritten = result.packetIds.toSet(),
                    ),
                )
            }
            SessionSendResult.Backpressure -> {
                effects += DeliveryEffect.StartTimer(DeliveryTimer.Retry(entry.id), DeliveryLimits.BACKPRESSURE_RETRY_MS)
                state.put(entry.copy(transmitting = false, held = true))
            }
            SessionSendResult.NoRoute, SessionSendResult.NoSession -> {
                effects += DeliveryEffect.Persist(entry.id, DeliveryStatus.Queued)
                effects += DeliveryEffect.StartTimer(DeliveryTimer.Retry(entry.id), DeliveryLimits.retryMs(entry.attempts))
                state.put(entry.copy(status = DeliveryStatus.Queued, transmitting = false, held = true))
            }
        }
        return settle(next, entry.to, effects)
    }

    private fun hopAcked(state: DeliveryState, event: DeliveryEvent.HopAcked, effects: MutableList<DeliveryEffect>): DeliveryState {
        val acked = event.packetIds.toSet()
        var next = state
        for (entry in state.entries.values) {
            if (!entry.written || entry.unacked.none { it in acked }) continue
            val left = entry.unacked - acked
            next = if (left.isEmpty()) {
                effects += DeliveryEffect.CancelTimer(DeliveryTimer.HopAckTimeout(entry.id))
                effects += DeliveryEffect.Persist(entry.id, DeliveryStatus.Sent)
                effects += DeliveryEffect.StartTimer(DeliveryTimer.AckTimeout(entry.id), DeliveryLimits.ACK_TIMEOUT_MS)
                next.put(entry.copy(status = DeliveryStatus.Sent, link = null, unacked = emptySet(), unwritten = emptySet(), hopTimeouts = 0))
            } else {
                next.put(entry.copy(unacked = left))
            }
        }
        return next
    }

    private fun written(state: DeliveryState, event: DeliveryEvent.Written, effects: MutableList<DeliveryEffect>): DeliveryState {
        val entry = state.entries.values.firstOrNull { it.written && event.packetId in it.unwritten } ?: return state
        val left = entry.unwritten - event.packetId
        if (left.isEmpty()) {
            effects += DeliveryEffect.StartTimer(DeliveryTimer.HopAckTimeout(entry.id), DeliveryLimits.hopAckTimeoutMs(entry.hopTimeouts))
        }
        return state.put(entry.copy(unwritten = left))
    }

    private fun linkDropped(state: DeliveryState, event: DeliveryEvent.LinkDropped, effects: MutableList<DeliveryEffect>): DeliveryState {
        val dropped = state.entries.values.filter { it.written && it.link == event.link }
        if (dropped.isEmpty()) return state
        var next = state.copy(requeuedOnLinkDrop = state.requeuedOnLinkDrop + dropped.size)
        // Queued only: the next transmit waits for the reachability that follows the drop (a session on
        // another link, or the peer back), so it never goes into a session that is about to close.
        for (entry in dropped) {
            next = requeue(next, entry, effects)
            effects += DeliveryEffect.StartTimer(DeliveryTimer.Retry(entry.id), DeliveryLimits.BACKPRESSURE_RETRY_MS)
            next = next.put(next.entries.getValue(entry.id).copy(held = true))
        }
        return next
    }

    private fun sessionEstablished(state: DeliveryState, event: DeliveryEvent.SessionEstablished, effects: MutableList<DeliveryEffect>): DeliveryState {
        var next = state
        for (entry in state.entries.values) {
            if (entry.to != event.peer) continue
            when {
                entry.status == DeliveryStatus.Sent -> {
                    effects += DeliveryEffect.CancelTimer(DeliveryTimer.AckTimeout(entry.id))
                    effects += DeliveryEffect.Persist(entry.id, DeliveryStatus.Queued)
                    next = next.put(entry.copy(status = DeliveryStatus.Queued, held = false))
                }
                // Sealed with the old keys and not hop-acked yet: a late hop ack must not make it Sent.
                entry.written -> next = requeue(next, entry, effects)
            }
        }
        return settle(next, event.peer, effects, releaseHeld = true)
    }

    private fun acked(state: DeliveryState, event: DeliveryEvent.Acked, effects: MutableList<DeliveryEffect>): DeliveryState {
        var next = state
        for (id in event.ids) {
            val entry = next.entries[id] ?: continue // a duplicate ack, or an ack for a message we never had
            if (entry.to != event.from) continue
            // Any status: a DELIVERY_ACK before the hop ack means the hop ack was lost (ADR-028).
            effects += DeliveryEffect.CancelTimer(DeliveryTimer.HopAckTimeout(id))
            effects += DeliveryEffect.CancelTimer(DeliveryTimer.AckTimeout(id))
            effects += DeliveryEffect.CancelTimer(DeliveryTimer.Retry(id))
            effects += DeliveryEffect.Persist(id, DeliveryStatus.Delivered)
            next = next.copy(entries = next.entries - id)
        }
        return settle(next, event.from, effects)
    }

    private fun timer(state: DeliveryState, timer: DeliveryTimer, effects: MutableList<DeliveryEffect>): DeliveryState {
        return when (timer) {
            is DeliveryTimer.HopAckTimeout -> {
                val entry = state.entries[timer.id]?.takeIf { it.written } ?: return state
                var next = requeue(state.copy(hopAckTimeouts = state.hopAckTimeouts + 1), entry, effects)
                next = next.put(next.entries.getValue(entry.id).copy(hopTimeouts = entry.hopTimeouts + 1))
                settle(next, entry.to, effects)
            }
            is DeliveryTimer.AckTimeout -> {
                val entry = state.entries[timer.id]?.takeIf { it.status == DeliveryStatus.Sent } ?: return state
                // Sent → Queued (no end-to-end ack in 30 s); settle moves it on to Sending at once when a path exists.
                effects += DeliveryEffect.Persist(entry.id, DeliveryStatus.Queued)
                settle(state.put(entry.copy(status = DeliveryStatus.Queued)), entry.to, effects)
            }
            is DeliveryTimer.Retry -> {
                val entry = state.entries[timer.id] ?: return state
                settle(state.put(entry.copy(held = false)), entry.to, effects)
            }
        }
    }

    /** A written attempt without its hop ack goes back to Queued (ADR-028). */
    private fun requeue(state: DeliveryState, entry: Delivery, effects: MutableList<DeliveryEffect>): DeliveryState {
        effects += DeliveryEffect.CancelTimer(DeliveryTimer.HopAckTimeout(entry.id))
        effects += DeliveryEffect.Persist(entry.id, DeliveryStatus.Queued)
        return state.put(entry.copy(status = DeliveryStatus.Queued, link = null, unacked = emptySet(), unwritten = emptySet()))
    }

    /**
     * Brings every entry for [peer] in line with reachability: with a path, Queued becomes Sending and the
     * oldest go out up to the window; without one, Sending that is not written becomes Queued (a written one
     * waits for its hop ack, a link drop or the hop-ack timeout). A held entry (it just failed) waits for its
     * retry timer unless [releaseHeld] (reachability changed), so a NoRoute that races a link loss cannot spin.
     */
    private fun settle(
        state: DeliveryState,
        peer: PeerId,
        effects: MutableList<DeliveryEffect>,
        releaseHeld: Boolean = false,
    ): DeliveryState {
        val path = peer in state.reachable
        var next = state
        var window = state.entries.values.count {
            it.to == peer && (it.status == DeliveryStatus.Sent || it.transmitting || it.written)
        }
        for (entry in state.entries.values) {
            if (entry.to != peer || entry.transmitting || entry.written || entry.status == DeliveryStatus.Sent) continue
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
