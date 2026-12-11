package com.yet1other.bit.messaging.sim

import com.yet1other.bit.testing.SimAir
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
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
}
