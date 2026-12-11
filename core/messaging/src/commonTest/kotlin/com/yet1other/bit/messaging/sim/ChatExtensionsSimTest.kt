package com.yet1other.bit.messaging.sim

import com.yet1other.bit.protocol.PeerCapabilities
import com.yet1other.bit.testing.SimAir
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes

/**
 * Replies, reactions, delete for everyone, read receipts and typing between two phones on the simulated air
 * (ADR draft 2026-12-11).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ChatExtensionsSimTest {

    private class Pair(val a: SimNode, val b: SimNode)

    private suspend fun TestScope.linkedPair(seed: Long): Pair {
        val air = SimAir(backgroundScope, seed) { testScheduler.currentTime }
        val a = SimNode("A", air, this, seed * 31 + 1).also { it.start() }
        val b = SimNode("B", air, this, seed * 31 + 2).also { it.start() }
        awaitUntil("a Ready link both ways", maxMs = 60_000) {
            a.runtime.nearby.value.isNotEmpty() && b.runtime.nearby.value.isNotEmpty()
        }
        return Pair(a, b)
    }

    @Test
    fun aReplyArrivesWithItsQuote() = runTest(timeout = 5.minutes) {
        val p = linkedPair(seed = 101)
        val question = p.a.send(p.a.chatWith(p.b), "lunch at 1?")
        awaitUntil("the question is delivered") { p.a.sentStatus()["lunch at 1?"] == "DELIVERED" }

        p.b.send(p.b.chatWith(p.a), "yes", replyTo = question)
        awaitUntil("the reply is delivered") { p.b.sentStatus()["yes"] == "DELIVERED" }

        val reply = p.a.chatRows(p.a.chatWith(p.b)).single { it.body == "yes" }
        assertContentEquals(question.toBytes(), reply.reply_to)
        assertEquals("lunch at 1?", reply.reply_body)
        assertEquals(true, reply.reply_mine, "A wrote the quoted message")
    }

    @Test
    fun reactionsArriveAndOnlyTheNewestSetCounts() = runTest(timeout = 5.minutes) {
        val p = linkedPair(seed = 102)
        val lunch = p.a.send(p.a.chatWith(p.b), "lunch at 1?")
        awaitUntil("the message is delivered") { p.a.sentStatus()["lunch at 1?"] == "DELIVERED" }
        val atB = p.b.chatWith(p.a)

        p.b.react(lunch, "👍", "🔥")
        p.b.react(lunch, "🔥") // at once: the first set may be superseded before it goes out
        awaitUntil("A has B's newest set") { p.a.reactions(p.a.chatWith(p.b)) == listOf("peer:🔥") }
        awaitUntil("B sees its set acked") { p.b.reactions(atB) == listOf("me:🔥") }

        p.b.react(lunch)
        awaitUntil("an empty set removes it at A") { p.a.reactions(p.a.chatWith(p.b)).isEmpty() }
        assertEquals(0, p.a.owedAcks(p.b), "every event acked")
    }

    @Test
    fun aPhoneWithoutReactionsIsNotSentThemUntilItUpdates() = runTest(timeout = 10.minutes) {
        val air = SimAir(backgroundScope, 103) { testScheduler.currentTime }
        val a = SimNode("A", air, this, 103 * 31 + 1).also { it.start() }
        val old = SimNode("B", air, this, 103 * 31 + 2, capabilities = PeerCapabilities.NONE).also { it.start() }
        awaitUntil("a session", maxMs = 60_000) { a.runtime.nearby.value.isNotEmpty() && old.runtime.nearby.value.isNotEmpty() }
        val hi = old.send(old.chatWith(a), "hi")
        awaitUntil("the text is delivered") { old.sentStatus()["hi"] == "DELIVERED" }

        a.react(hi, "👋")
        advanceTimeBy(2.minutes)
        assertEquals(listOf("me:👋?"), a.reactions(a.chatWith(old)), "held for a phone that does not announce reactions")
        assertEquals(emptyList(), old.reactions(old.chatWith(a)))

        old.kill()
        old.capabilities = PeerCapabilities.SUPPORTED
        old.start()
        awaitUntil("sent once the updated phone's session announces reactions") {
            old.reactions(old.chatWith(a)) == listOf("peer:👋") && a.reactions(a.chatWith(old)) == listOf("me:👋")
        }
    }

    @Test
    fun deleteForEveryoneRemovesTheMessageAndItsReactionsOnBothPhones() = runTest(timeout = 5.minutes) {
        val p = linkedPair(seed = 104)
        val atA = p.a.chatWith(p.b)
        val atB = p.b.chatWith(p.a)
        val oops = p.a.send(atA, "wrong chat, sorry")
        p.a.send(atA, "see you at 1")
        awaitUntil("both delivered") { p.a.sentStatus().values.all { it == "DELIVERED" } && p.a.sentStatus().size == 2 }
        p.b.react(oops, "😂")
        awaitUntil("A sees the reaction") { p.a.reactions(atA) == listOf("peer:😂") }

        p.a.delete(oops)
        assertEquals(listOf("see you at 1"), p.a.chatRows(atA).map { it.body }, "gone here at once")
        awaitUntil("gone at B too") { p.b.chatRows(atB).map { it.body } == listOf("see you at 1") }
        assertEquals(emptyList(), p.b.reactions(atB), "B's reaction on it went with it")
        awaitUntil("the DELETE is acked") { p.a.runtime.diagnostics().openDeliveries == 0 }
        assertEquals(0, p.b.owedAcks(p.a))
    }
}
