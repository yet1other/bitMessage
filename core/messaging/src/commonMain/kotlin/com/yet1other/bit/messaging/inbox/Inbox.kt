package com.yet1other.bit.messaging.inbox

import com.yet1other.bit.common.Log
import com.yet1other.bit.common.bytes.Decoded
import com.yet1other.bit.common.state.WallClock
import com.yet1other.bit.database.chat.ChatDao
import com.yet1other.bit.database.message.MessageDao
import com.yet1other.bit.database.message.NewIncoming
import com.yet1other.bit.messaging.MessageId
import com.yet1other.bit.messaging.delivery.DeliveryEvent
import com.yet1other.bit.messaging.inner.InnerPayload
import com.yet1other.bit.protocol.InboundPayload
import com.yet1other.bit.protocol.SessionLayer
import com.yet1other.bit.protocol.SessionSendResult
import com.yet1other.bit.transport.PeerId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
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
)

/**
 * The receiving side of architecture §3.1 / ADR-009: a PRIVATE_MESSAGE is stored with its pending ack in one
 * transaction, and only then acked. Duplicates (same message id) are acked again and shown once. Acks are
 * batched (≤ 32 ids, flushed after 200 ms). A `pending_ack` row is deleted only when the DELIVERY_ACK carrying
 * it was hop-acked, i.e. the sender opened it (ADR-028); until then it goes out again whenever the peer is
 * reachable, so an ack lost with a link is not lost. DELIVERY_ACKs go to the delivery engine.
 */
class Inbox(
    private val scope: CoroutineScope,
    private val session: SessionLayer,
    private val chats: ChatDao,
    private val messages: MessageDao,
    private val wall: WallClock,
    private val onAck: (DeliveryEvent.Acked) -> Unit,
) {
    private val owed = Channel<Pair<PeerId, MessageId>>(Channel.UNLIMITED)

    /** DELIVERY_ACK packets on the way: packet id → (peer, the message ids it acks). Confined to [scope]. */
    private val acksInFlight = HashMap<Long, Pair<PeerId, List<MessageId>>>()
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
                val (peer, acked) = acksInFlight.remove(id) ?: continue
                messages.deletePendingAcks(peer.toBytes(), acked.map { it.toBytes() })
            }
        }
    }

    /** The peer has a path again: send every ack it is still owed (they survive restarts in the database). */
    fun peerReachable(peer: PeerId) {
        scope.launch {
            val ids = messages.pendingAcks(peer.toBytes()).map(MessageId::of)
            ids.chunked(InnerPayload.MAX_ACK_IDS).forEach { sendAck(peer, it) }
        }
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
                    onAck(DeliveryEvent.Acked(inner.messageIds, payload.from))
                }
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
            ),
        )
        mutableCounters.update {
            if (inserted) it.copy(messagesReceived = it.messagesReceived + 1)
            else it.copy(duplicateMessagesReceived = it.duplicateMessagesReceived + 1)
        }
        // Committed: now the ack may go (architecture §8.3).
        owed.send(payload.from to message.messageId)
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
            result.packetIds.forEach { acksInFlight[it] = peer to ids }
        }
        // The rows stay in pending_ack until the hop ack (onHopAck); peerReachable sends them again meanwhile.
    }

    private companion object {
        const val TAG = "Inbox"
        const val ACK_FLUSH_MS = 200L
    }
}
