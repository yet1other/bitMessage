package com.yet1other.bit.database.message

import app.cash.sqldelight.async.coroutines.synchronous
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.yet1other.bit.common.AppDispatchers
import com.yet1other.bit.database.AppDatabase
import com.yet1other.bit.database.chat.DefaultChatDao
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MessageDaoTest {

    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).also {
        AppDatabase.Schema.synchronous().create(it)
    }
    private val database = AppDatabase(driver)
    private val peer = ByteArray(8) { 7 }

    private fun TestScope.daos(): Pair<DefaultChatDao, DefaultMessageDao> {
        val dispatchers = AppDispatchers(io = StandardTestDispatcher(testScheduler))
        return DefaultChatDao(database, dispatchers) to DefaultMessageDao(database, dispatchers)
    }

    private fun id(n: Int) = ByteArray(16) { n.toByte() }

    @Test
    fun aPeerHasOnePrivateChat() = runTest {
        val (chats, _) = daos()

        val first = chats.ensurePrivateChat(peer, nowMs = 1)
        val second = chats.ensurePrivateChat(peer, nowMs = 2)

        assertEquals(first, second)
        assertEquals(1, chats.chatSummaries().first().size)
        assertContentEquals(peer, chats.peerOf(first))
    }

    @Test
    fun anOutgoingMessageAndItsOutboxEntryAreWrittenTogether() = runTest {
        val (chats, messages) = daos()
        val chat = chats.ensurePrivateChat(peer, 1)

        val seq1 = messages.insertOutgoing(NewOutgoing(id(1), chat, peer, "a", 10, 999, MessageStatus.SENDING))
        val seq2 = messages.insertOutgoing(NewOutgoing(id(2), chat, peer, "b", 11, 999, MessageStatus.QUEUED))

        assertEquals(listOf(1L, 2L), listOf(seq1, seq2))
        assertEquals(listOf("PENDING", "PENDING"), messages.openOutbox().map { it.state })
        assertEquals(listOf("SENDING", "QUEUED"), messages.messages(chat).first().map { it.status })
        assertEquals("b", chats.chatSummaries().first().single().last_body)
    }

    @Test
    fun theOutboxStatesMoveTheMessageStatus() = runTest {
        val (chats, messages) = daos()
        val chat = chats.ensurePrivateChat(peer, 1)
        messages.insertOutgoing(NewOutgoing(id(1), chat, peer, "a", 10, 999, MessageStatus.SENDING))

        messages.markInFlight(id(1), packetId = 42)
        assertEquals("SENDING", messages.messages(chat).first().single().status, "written, no hop ack yet (ADR-028)")
        assertEquals("IN_FLIGHT", messages.openOutbox().single().state)

        messages.markSent(id(1))
        assertEquals("SENT", messages.messages(chat).first().single().status, "hop-acked")
        val open = messages.openOutbox().single()
        assertEquals("IN_FLIGHT", open.state)
        assertEquals("SENT", open.status, "a restart sees the hop ack and waits for the end-to-end ack")

        messages.markPending(id(1), MessageStatus.QUEUED)
        assertEquals("QUEUED", messages.messages(chat).first().single().status)

        messages.markDelivered(id(1), atMs = 50)
        messages.markDelivered(id(1), atMs = 60) // idempotent
        val row = messages.messages(chat).first().single()
        assertEquals("DELIVERED", row.status)
        assertEquals(50L, row.delivered_at)
        assertTrue(messages.openOutbox().isEmpty())

        messages.markPending(id(1), MessageStatus.SENDING)
        assertEquals("DELIVERED", messages.messages(chat).first().single().status, "Delivered never goes back")
    }

    @Test
    fun aDuplicateIncomingMessageIsStoredOnceButOwedAnAckAgain() = runTest {
        val (chats, messages) = daos()
        val chat = chats.ensurePrivateChat(peer, 1)
        val incoming = NewIncoming(id(9), chat, peer, senderSeq = 1, sentAtMs = 100, receivedAtMs = 105, body = "hi", hops = 0)

        assertTrue(messages.insertIncoming(incoming))
        messages.deletePendingAcks(peer, listOf(id(9)))
        assertFalse(messages.insertIncoming(incoming))

        assertEquals(1, messages.messages(chat).first().size)
        assertEquals(1, messages.pendingAcks(peer).size)
    }

    @Test
    fun incomingSortsByMinOfSentAndReceivedButNeverBeforeTheSendersEarlierMessage() = runTest {
        val (chats, messages) = daos()
        val chat = chats.ensurePrivateChat(peer, 1)

        messages.insertIncoming(NewIncoming(id(1), chat, peer, 1, sentAtMs = 500, receivedAtMs = 600, body = "one", hops = 0))
        // Sender's clock went back: sent_at 200 < the first message's key; clamped to 500.
        messages.insertIncoming(NewIncoming(id(2), chat, peer, 2, sentAtMs = 200, receivedAtMs = 700, body = "two", hops = 0))

        val rows = messages.messages(chat).first()
        assertEquals(listOf("one", "two"), rows.map { it.body })
        assertEquals(listOf(500L, 500L), rows.map { it.sort_key })
    }

    @Test
    fun aReplyCarriesTheQuotedMessageWhenThisPhoneHasIt() = runTest {
        val (chats, messages) = daos()
        val chat = chats.ensurePrivateChat(peer, 1)
        messages.insertIncoming(NewIncoming(id(1), chat, peer, 1, sentAtMs = 100, receivedAtMs = 100, body = "lunch?", hops = 0))
        messages.insertOutgoing(NewOutgoing(id(2), chat, peer, "yes", 200, 999, MessageStatus.QUEUED, replyTo = id(1)))
        messages.insertIncoming(
            NewIncoming(id(3), chat, peer, 2, sentAtMs = 300, receivedAtMs = 300, body = "?", hops = 0, replyTo = id(7)),
        )

        val (question, answer, orphan) = messages.messages(chat).first()
        assertEquals(null, question.reply_to)
        assertContentEquals(id(1), answer.reply_to)
        assertEquals("lunch?", answer.reply_body)
        assertEquals(false, answer.reply_mine)
        assertContentEquals(id(7), orphan.reply_to, "the id is kept even when the quoted message never arrived")
        assertEquals(null, orphan.reply_body)
        assertContentEquals(id(1), messages.outgoingForSend(id(2))!!.reply_to)
    }

    @Test
    fun schemaOneMigratesToTwoAndKeepsItsMessages() {
        val old = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        // The message table as schema 1 created it (M2, before replies).
        old.execute(
            null,
            """
            CREATE TABLE message (
                message_id BLOB NOT NULL PRIMARY KEY, chat_id INTEGER NOT NULL, sender BLOB, sender_seq INTEGER NOT NULL,
                sent_at INTEGER NOT NULL, received_at INTEGER, sort_key INTEGER NOT NULL, kind TEXT NOT NULL,
                body TEXT NOT NULL, status TEXT NOT NULL, delivered_at INTEGER, hops INTEGER
            )
            """.trimIndent(),
            0,
        )
        old.execute(null, "INSERT INTO message VALUES (X'01', 1, NULL, 1, 10, NULL, 10, 'TEXT', 'old', 'SENT', NULL, NULL)", 0)

        AppDatabase.Schema.synchronous().migrate(old, oldVersion = 1, newVersion = AppDatabase.Schema.version)

        val replyTo = old.executeQuery(
            null,
            "SELECT body, reply_to FROM message",
            { cursor ->
                cursor.next()
                app.cash.sqldelight.db.QueryResult.Value(cursor.getString(0) to cursor.getBytes(1))
            },
            0,
        ).value
        assertEquals("old" to null, replyTo)
    }
}
