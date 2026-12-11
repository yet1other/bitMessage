package com.yet1other.bit.database.message

import app.cash.sqldelight.async.coroutines.awaitAsList
import app.cash.sqldelight.async.coroutines.awaitAsOne
import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.yet1other.bit.common.AppDispatchers
import com.yet1other.bit.database.AppDatabase
import com.yet1other.bit.database.MessagesOfChat
import com.yet1other.bit.database.OpenEntries
import com.yet1other.bit.database.EventToSend
import com.yet1other.bit.database.OutgoingForSend
import com.yet1other.bit.database.ReactionsOfChat
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/** Status values in the `message` table (architecture §4.3, M1 states). */
object MessageStatus {
    const val QUEUED = "QUEUED"
    const val SENDING = "SENDING"
    const val SENT = "SENT"
    const val DELIVERED = "DELIVERED"
    const val RECEIVED = "RECEIVED"
}

class NewOutgoing(
    val messageId: ByteArray,
    val chatId: Long,
    val recipient: ByteArray,
    val body: String,
    val nowMs: Long,
    val expiresAtMs: Long,
    val status: String,
    /** The message this one replies to, or null. */
    val replyTo: ByteArray? = null,
)

class NewIncoming(
    val messageId: ByteArray,
    val chatId: Long,
    val sender: ByteArray,
    val senderSeq: Long,
    val sentAtMs: Long,
    val receivedAtMs: Long,
    val body: String,
    val hops: Int,
    /** The message this one replies to, or null. It may name a message this phone never got. */
    val replyTo: ByteArray? = null,
)

/** This phone's reactor value in the reaction tables. */
private val OWN = ByteArray(0)

/** This phone's whole reaction set on one message, to store and send (ADR draft 2026-12-11). */
class OwnReactions(
    val eventId: ByteArray,
    val target: ByteArray,
    val emoji: List<String>,
    val nowMs: Long,
    val expiresAtMs: Long,
)

sealed interface OwnReactionsResult {
    /**
     * Stored with a new Outbox entry for [recipient]. [replaced]: the earlier set's event, if it was still
     * unacked; its Outbox entry is now DONE and must not be sent (the new set supersedes it).
     */
    class Committed(val recipient: ByteArray, val version: Long, val replaced: ByteArray?) : OwnReactionsResult

    /** The set is the one already stored: nothing written. */
    data object Unchanged : OwnReactionsResult

    /** The message is not in a private chat on this phone. */
    data object NoSuchMessage : OwnReactionsResult
}

/** A peer's whole reaction set on one message, as received. */
class PeerReactions(
    val eventId: ByteArray,
    val target: ByteArray,
    val reactor: ByteArray,
    val version: Long,
    val emoji: List<String>,
    val receivedAtMs: Long,
)

/**
 * Messages, the Outbox and owed acks. Every write that the crash table of architecture §8.3 names is one
 * transaction here: message + Outbox entry, message + pending ack, Outbox state + message status.
 */
interface MessageDao {
    fun messages(chatId: Long): Flow<List<MessagesOfChat>>

    /** The message row and its Outbox entry, atomically (ADR-009). Returns the sender sequence used. */
    suspend fun insertOutgoing(message: NewOutgoing): Long

    /**
     * The message and its pending ack, atomically. Returns false for a duplicate (same message id): nothing is
     * inserted except the ack it is owed again.
     */
    suspend fun insertIncoming(message: NewIncoming): Boolean

    suspend fun outgoingForSend(messageId: ByteArray): OutgoingForSend?

    suspend fun openOutbox(): List<OpenEntries>

    /** Outbox PENDING + the message's status (QUEUED or SENDING). */
    suspend fun markPending(messageId: ByteArray, status: String)

    /** Outbox IN_FLIGHT with the packet id + message SENDING: written to a link, no hop ack yet (ADR-028). */
    suspend fun markInFlight(messageId: ByteArray, packetId: Long)

    /** Message SENT: the next phone acknowledged it (hop ack, ADR-028). The Outbox entry stays IN_FLIGHT. */
    suspend fun markSent(messageId: ByteArray)

    /** Outbox DONE + message DELIVERED. Idempotent. */
    suspend fun markDelivered(messageId: ByteArray, atMs: Long)

    suspend fun pendingAcks(peer: ByteArray): List<ByteArray>

    suspend fun deletePendingAcks(peer: ByteArray, messageIds: List<ByteArray>)

    /** An Outbox event entry still to send (its recipient and payload), or null. */
    suspend fun eventToSend(eventId: ByteArray): EventToSend?

    fun reactions(chatId: Long): Flow<List<ReactionsOfChat>>

    /**
     * Replaces this phone's reactions on [OwnReactions.target] and queues their event, atomically. The version is
     * max(now, last + 1), so it grows even when the wall clock steps back. [encode] builds the payload from it.
     */
    suspend fun setOwnReactions(set: OwnReactions, encode: (version: Long) -> ByteArray): OwnReactionsResult

    /**
     * A peer's set, atomically with the ack it is owed (always owed, so a resend stops even when the set is not
     * used). Used only for a message in that peer's private chat and a version above the one stored. Returns
     * whether it was used.
     */
    suspend fun applyPeerReactions(set: PeerReactions): Boolean
}

@Inject
internal class DefaultMessageDao(
    private val database: AppDatabase,
    private val dispatchers: AppDispatchers,
) : MessageDao {

    private val messages get() = database.messageQueries
    private val outbox get() = database.outboxQueries
    private val reactions get() = database.reactionQueries

    override fun messages(chatId: Long): Flow<List<MessagesOfChat>> =
        messages.messagesOfChat(chatId).asFlow().mapToList(dispatchers.io)

    override suspend fun insertOutgoing(message: NewOutgoing): Long = withContext(dispatchers.io) {
        database.transactionWithResult {
            val seq = messages.nextOwnSeq().awaitAsOne()
            messages.insertOutgoing(
                message_id = message.messageId,
                chat_id = message.chatId,
                sender_seq = seq,
                sent_at = message.nowMs,
                sort_key = message.nowMs,
                body = message.body,
                status = message.status,
                reply_to = message.replyTo,
            )
            outbox.insert(message.messageId, message.recipient, message.expiresAtMs)
            database.chatQueries.touchChat(message.nowMs, message.chatId)
            seq
        }
    }

    override suspend fun insertIncoming(message: NewIncoming): Boolean = withContext(dispatchers.io) {
        database.transactionWithResult {
            outbox.insertPendingAck(message.messageId, message.sender, message.receivedAtMs)
            if (messages.countById(message.messageId).awaitAsOne() > 0) return@transactionWithResult false
            // §6.3: min(sent_at, received_at), never before an earlier message of the same sender.
            val previous = messages.maxSortKeyBefore(message.chatId, message.sender, message.senderSeq)
                .awaitAsOneOrNull()?.max_key ?: Long.MIN_VALUE
            val sortKey = maxOf(minOf(message.sentAtMs, message.receivedAtMs), previous)
            messages.insertIncoming(
                message_id = message.messageId,
                chat_id = message.chatId,
                sender = message.sender,
                sender_seq = message.senderSeq,
                sent_at = message.sentAtMs,
                received_at = message.receivedAtMs,
                sort_key = sortKey,
                body = message.body,
                hops = message.hops.toLong(),
                reply_to = message.replyTo,
            )
            database.chatQueries.touchChat(sortKey, message.chatId)
            true
        }
    }

    override suspend fun outgoingForSend(messageId: ByteArray): OutgoingForSend? = withContext(dispatchers.io) {
        messages.outgoingForSend(messageId).awaitAsOneOrNull()
    }

    override suspend fun openOutbox(): List<OpenEntries> = withContext(dispatchers.io) {
        outbox.openEntries().awaitAsList()
    }

    override suspend fun markPending(messageId: ByteArray, status: String) = withContext(dispatchers.io) {
        database.transaction {
            outbox.markPending(messageId)
            messages.setStatus(status, messageId)
        }
    }

    override suspend fun markInFlight(messageId: ByteArray, packetId: Long) = withContext(dispatchers.io) {
        database.transaction {
            outbox.markInFlight(packetId, messageId)
            messages.setStatus(MessageStatus.SENDING, messageId)
        }
    }

    override suspend fun markSent(messageId: ByteArray) = withContext(dispatchers.io) {
        messages.setStatus(MessageStatus.SENT, messageId)
        Unit
    }

    override suspend fun markDelivered(messageId: ByteArray, atMs: Long) = withContext(dispatchers.io) {
        database.transaction {
            outbox.markDone(messageId)
            messages.setDelivered(atMs, messageId)
        }
    }

    override suspend fun pendingAcks(peer: ByteArray): List<ByteArray> = withContext(dispatchers.io) {
        outbox.pendingAcksFor(peer).awaitAsList()
    }

    override suspend fun deletePendingAcks(peer: ByteArray, messageIds: List<ByteArray>) = withContext(dispatchers.io) {
        database.transaction {
            messageIds.forEach { outbox.deletePendingAck(it, peer) }
        }
    }

    override suspend fun eventToSend(eventId: ByteArray): EventToSend? = withContext(dispatchers.io) {
        outbox.eventToSend(eventId).awaitAsOneOrNull()
    }

    override fun reactions(chatId: Long): Flow<List<ReactionsOfChat>> =
        reactions.reactionsOfChat(chatId).asFlow().mapToList(dispatchers.io)

    override suspend fun setOwnReactions(set: OwnReactions, encode: (version: Long) -> ByteArray): OwnReactionsResult =
        withContext(dispatchers.io) {
            database.transactionWithResult {
                val recipient = reactions.peerOfMessage(set.target).awaitAsOneOrNull()?.peer_id
                    ?: return@transactionWithResult OwnReactionsResult.NoSuchMessage
                val last = reactions.setOf(set.target, OWN).awaitAsOneOrNull()
                if (last != null && current(set.target, OWN) == set.emoji) {
                    return@transactionWithResult OwnReactionsResult.Unchanged
                }
                if (last == null && set.emoji.isEmpty()) return@transactionWithResult OwnReactionsResult.Unchanged
                val version = maxOf(set.nowMs, (last?.version ?: 0) + 1)
                val replaced = last?.event_id?.takeIf { outbox.stateOf(it).awaitAsOneOrNull() != "DONE" }
                if (replaced != null) outbox.markDone(replaced)
                write(set.target, OWN, set.emoji, version, set.eventId)
                outbox.insertEvent(set.eventId, recipient, KIND_REACTION, set.expiresAtMs, encode(version))
                OwnReactionsResult.Committed(recipient, version, replaced)
            }
        }

    override suspend fun applyPeerReactions(set: PeerReactions): Boolean = withContext(dispatchers.io) {
        database.transactionWithResult {
            outbox.insertPendingAck(set.eventId, set.reactor, set.receivedAtMs)
            if (set.reactor.isEmpty()) return@transactionWithResult false
            if (reactions.countInPrivateChat(set.target, set.reactor).awaitAsOne() == 0L) return@transactionWithResult false
            val last = reactions.setOf(set.target, set.reactor).awaitAsOneOrNull()
            if (last != null && last.version >= set.version) return@transactionWithResult false
            write(set.target, set.reactor, set.emoji, set.version, set.eventId)
            true
        }
    }

    private suspend fun current(target: ByteArray, reactor: ByteArray): List<String> =
        reactions.reactionsOf(target, reactor).awaitAsList()

    private suspend fun write(target: ByteArray, reactor: ByteArray, emoji: List<String>, version: Long, event: ByteArray) {
        reactions.clearReactions(target, reactor)
        emoji.forEachIndexed { i, e -> reactions.insertReaction(target, reactor, e, i.toLong()) }
        reactions.putSet(target, reactor, version, event)
    }

    private companion object {
        const val KIND_REACTION = "REACTION"
    }
}
