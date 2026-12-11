package com.yet1other.bit.messaging.inbox

import com.yet1other.bit.common.Log
import com.yet1other.bit.common.bytes.Decoded
import com.yet1other.bit.common.state.WallClock
import com.yet1other.bit.database.chat.ChatDao
import com.yet1other.bit.database.message.MessageDao
import com.yet1other.bit.database.message.NewIncoming
import com.yet1other.bit.database.message.PeerDelete
import com.yet1other.bit.database.message.PeerReactions
import com.yet1other.bit.messaging.MessageId
import com.yet1other.bit.messaging.delivery.DeliveryEvent
import com.yet1other.bit.messaging.inner.InnerPayload
import com.yet1other.bit.protocol.InboundPayload
import com.yet1other.bit.protocol.SessionLayer
import com.yet1other.bit.protocol.SessionSendResult
import com.yet1other.bit.transport.LinkId
import com.yet1other.bit.transport.PeerId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Receiver counters of architecture §9.3 (delivery part). */
data class InboxCounters(
    val messagesReceived: Long = 0,
    val duplicateMessagesReceived: Long = 0,
    val acksSent: Long = 0,
    val acksReceived: Long = 0,
    val malformedPayloads: Long = 0,
    /** Times the owed acks went out again because a link that carried one without a hop ack was gone. */
    val acksResentOnLinkDrop: Long = 0,
    /**
     * DELIVERY_ACK packets the session layer refused, by reason; not retried before M3. NoRoute and NoSession
     * follow every ordinary loss of the last link to a peer; Backpressure (a full link queue) does not.
     */
    val acksNotSentBackpressure: Long = 0,
    val acksNotSentNoRoute: Long = 0,
    val acksNotSentNoSession: Long = 0,
)

/**
 * The receiving side of architecture §3.1 / ADR-009: a PRIVATE_MESSAGE is stored with its pending ack in one
 * transaction, and only then acked. Duplicates (same message id) are acked again and shown once. Acks are
 * batched (≤ 32 ids, flushed after 200 ms). A `pending_ack` row is deleted only when the DELIVERY_ACK carrying
 * it was hop-acked, i.e. the sender opened it (ADR-028); until then it goes out again whenever the peer is
 * reachable (a new session) and whenever the link it was written to is gone, so an ack lost with a link is not
 * lost, also when the session stays. DELIVERY_ACKs go to the delivery engine.
 */
class Inbox(
    private val scope: CoroutineScope,
    private val session: SessionLayer,
    private val chats: ChatDao,
    private val messages: MessageDao,
    private val wall: WallClock,
    /**
     * The Ready links now: the same value the mesh picks a link from (`LinkManager.links`). A link id is a local
     * counter: once it left this set it never comes back.
     */
    private val readyLinks: () -> Set<LinkId>,
    /** To delivery: an ack received, or this phone's own entries a peer's delete made pointless. */
    private val toDelivery: (DeliveryEvent) -> Unit,
) {
    private val owed = Channel<Pair<PeerId, MessageId>>(Channel.UNLIMITED)

    private class AckInFlight(val peer: PeerId, val ids: List<MessageId>, val link: LinkId)

    /**
     * DELIVERY_ACK packets on the way, by packet id, each on a link that was Ready when it was recorded. Confined
     * to [scope]. Bounded by the links: an entry whose link is gone is removed at the next [linksChanged].
     */
    private val acksInFlight = HashMap<Long, AckInFlight>()
    private val mutableCounters = MutableStateFlow(InboxCounters())
    val counters: StateFlow<InboxCounters> = mutableCounters.asStateFlow()

    init {
        scope.launch { session.received.collect { receive(it) } }
        scope.launch { batchAcks() }
    }

    /** Hop acks: a DELIVERY_ACK the sender opened is done, its `pending_ack` rows go. */
    fun onHopAck(packetIds: List<Long>) {
        scope.launch {
            for (id in packetIds) {
                val ack = acksInFlight.remove(id) ?: continue
                messages.deletePendingAcks(ack.peer.toBytes(), ack.ids.map { it.toBytes() })
            }
        }
    }

    /** The peer has a path again: send every ack it is still owed (they survive restarts in the database). */
    fun peerReachable(peer: PeerId) {
        scope.launch { sendOwed(peer) }
    }

    /**
     * The Ready set changed. A DELIVERY_ACK written to a link that is gone and not hop-acked may be lost, and when
     * the session stays (a duplicate link closed) no new session sends it again: every peer that had one on a gone
     * link is sent all its owed acks now. A peer without a session gets NoSession here and its acks at the next
     * session. The whole set is compared, not the difference of two samples: a link that came and went between
     * two samples of the conflated `links` flow is caught too.
     */
    fun linksChanged() {
        scope.launch { resendFromGoneLinks() }
    }

    private suspend fun resendFromGoneLinks() {
        val ready = readyLinks()
        val lost = acksInFlight.filterValues { it.link !in ready }
        if (lost.isEmpty()) return
        lost.keys.forEach(acksInFlight::remove)
        mutableCounters.update { it.copy(acksResentOnLinkDrop = it.acksResentOnLinkDrop + 1) }
        lost.values.map { it.peer }.distinct().forEach { sendOwed(it) }
    }

    private suspend fun sendOwed(peer: PeerId) {
        val ids = messages.pendingAcks(peer.toBytes()).map(MessageId::of)
        ids.chunked(InnerPayload.MAX_ACK_IDS).forEach { sendAck(peer, it) }
    }

    private suspend fun receive(payload: InboundPayload) {
        when (val decoded = InnerPayload.decode(payload.inner)) {
            is Decoded.Malformed -> {
                mutableCounters.update { it.copy(malformedPayloads = it.malformedPayloads + 1) }
                Log.w(TAG, "malformed inner payload: ${decoded.reason}")
            }
            is Decoded.Ok -> when (val inner = decoded.value) {
                is InnerPayload.PrivateMessage -> store(payload, inner)
                is InnerPayload.DeliveryAck -> {
                    mutableCounters.update { it.copy(acksReceived = it.acksReceived + 1) }
                    toDelivery(DeliveryEvent.Acked(inner.messageIds, payload.from))
                }
                is InnerPayload.Reactions -> react(payload, inner)
                is InnerPayload.Delete -> delete(payload, inner)
                // Not sent by anyone yet (the read and typing commits come next).
                is InnerPayload.Read, is InnerPayload.Typing -> Unit
            }
        }
    }

    private suspend fun store(payload: InboundPayload, message: InnerPayload.PrivateMessage) {
        val now = wall.nowEpochMs()
        val sender = payload.from.toBytes()
        val chat = chats.ensurePrivateChat(sender, now)
        val inserted = messages.insertIncoming(
            NewIncoming(
                messageId = message.messageId.toBytes(),
                chatId = chat,
                sender = sender,
                senderSeq = message.senderSeq,
                sentAtMs = message.sentAtMs,
                receivedAtMs = now,
                body = message.text,
                hops = payload.hops,
                replyTo = message.replyTo?.toBytes(),
            ),
        )
        mutableCounters.update {
            if (inserted) it.copy(messagesReceived = it.messagesReceived + 1)
            else it.copy(duplicateMessagesReceived = it.duplicateMessagesReceived + 1)
        }
        // Committed: now the ack may go (architecture §8.3).
        owed.send(payload.from to message.messageId)
    }

    /** A peer's reaction set: stored if it is newer, acked either way, so the peer stops resending it. */
    private suspend fun react(payload: InboundPayload, reactions: InnerPayload.Reactions) {
        messages.applyPeerReactions(
            PeerReactions(
                eventId = reactions.eventId.toBytes(),
                target = reactions.target.toBytes(),
                reactor = payload.from.toBytes(),
                version = reactions.version,
                emoji = reactions.emoji,
                receivedAtMs = wall.nowEpochMs(),
            ),
        )
        owed.send(payload.from to reactions.eventId)
    }

    /**
     * A peer's delete for everyone: removes only that peer's own messages, remembers the rest so they are not shown
     * if they arrive later, drops this phone's reaction events on them, and acks it.
     */
    private suspend fun delete(payload: InboundPayload, delete: InnerPayload.Delete) {
        val result = messages.applyPeerDelete(
            PeerDelete(delete.eventId.toBytes(), payload.from.toBytes(), delete.targets.map(MessageId::toBytes), wall.nowEpochMs()),
        )
        if (result.cancelled.isNotEmpty()) toDelivery(DeliveryEvent.Cancelled(result.cancelled.map(MessageId::of)))
        owed.send(payload.from to delete.eventId)
    }

    private suspend fun batchAcks() {
        while (true) {
            val first = owed.receiveCatching().getOrNull() ?: return
            val batch = LinkedHashMap<PeerId, MutableList<MessageId>>()
            batch.getOrPut(first.first) { mutableListOf() } += first.second
            withTimeoutOrNull(ACK_FLUSH_MS) {
                while (batch.values.all { it.size < InnerPayload.MAX_ACK_IDS }) {
                    val (peer, id) = owed.receive()
                    batch.getOrPut(peer) { mutableListOf() } += id
                }
            }
            batch.forEach { (peer, ids) -> ids.distinct().chunked(InnerPayload.MAX_ACK_IDS).forEach { sendAck(peer, it) } }
        }
    }

    private suspend fun sendAck(peer: PeerId, ids: List<MessageId>) {
        val result = session.send(peer, InnerPayload.encode(InnerPayload.DeliveryAck(ids)))
        if (result is SessionSendResult.Sent) {
            mutableCounters.update { it.copy(acksSent = it.acksSent + 1) }
            if (result.link !in readyLinks()) {
                // The link went while we waited for the session owner (or before the links collector saw it):
                // send again. The mesh picks only from the Ready set, and a gone link id never comes back, so
                // this ends.
                mutableCounters.update { it.copy(acksResentOnLinkDrop = it.acksResentOnLinkDrop + 1) }
                scope.launch { sendOwed(peer) }
            } else {
                // No suspension between the check and the record: if the link goes after this, the Ready set
                // changes after it. `links` is conflated, though: a set equal to the one the collector saw last
                // (the link came and went) emits nothing. So the entry is checked again after
                // [GONE_LINK_CHECK_MS] in any case; that also bounds acksInFlight.
                result.packetIds.forEach { acksInFlight[it] = AckInFlight(peer, ids, result.link) }
                scope.launch {
                    delay(GONE_LINK_CHECK_MS)
                    if (result.packetIds.any { it in acksInFlight }) resendFromGoneLinks()
                }
            }
        } else {
            // Backpressure, NoRoute, NoSession: no retry before M3. The sender's ack timeout brings the message
            // again and its duplicate is acked again; a new session or a gone link with acks on it also resends.
            mutableCounters.update {
                when (result) {
                    SessionSendResult.Backpressure -> it.copy(acksNotSentBackpressure = it.acksNotSentBackpressure + 1)
                    SessionSendResult.NoRoute -> it.copy(acksNotSentNoRoute = it.acksNotSentNoRoute + 1)
                    SessionSendResult.NoSession -> it.copy(acksNotSentNoSession = it.acksNotSentNoSession + 1)
                    is SessionSendResult.Sent -> it
                }
            }
        }
        // The rows stay in pending_ack until the hop ack (onHopAck); peerReachable and linksChanged send them
        // again meanwhile.
    }

    private companion object {
        const val TAG = "Inbox"
        const val ACK_FLUSH_MS = 200L

        /** The hop-ack timeout of a message (ADR-028): a missed link loss delays an ack by at most this. */
        const val GONE_LINK_CHECK_MS = 5_000L
    }
}
