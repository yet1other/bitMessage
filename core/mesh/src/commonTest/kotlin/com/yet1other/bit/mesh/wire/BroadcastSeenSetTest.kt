package com.yet1other.bit.mesh.wire

import com.yet1other.bit.transport.PeerId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BroadcastSeenSetTest {

    @Test
    fun anEntryLasts30Minutes() {
        val seen = BroadcastSeenSet()
        seen.record(PeerId(1), PacketId(9), nowMs = 0)

        assertTrue(seen.contains(PeerId(1), PacketId(9), nowMs = 30 * 60_000L - 1))
        assertFalse(seen.contains(PeerId(1), PacketId(9), nowMs = 30 * 60_000L))
    }

    @Test
    fun aFullSetRefusesInsteadOfEvicting() {
        val seen = BroadcastSeenSet(capacity = 3, perSender = 3)
        repeat(3) { seen.record(PeerId(it.toLong()), PacketId(1), nowMs = 0) }

        assertFalse(seen.hasRoom(PeerId(7), nowMs = 1))
        assertTrue(seen.contains(PeerId(0), PacketId(1), nowMs = 1), "the oldest entry stays")
        assertTrue(seen.hasRoom(PeerId(7), nowMs = 30 * 60_000L), "room again once entries expire")
    }

    @Test
    fun aSenderOverItsBudgetIsRefusedAndOthersAreNot() {
        val seen = BroadcastSeenSet(capacity = 10, perSender = 2)
        seen.record(PeerId(1), PacketId(1), nowMs = 0)
        seen.record(PeerId(1), PacketId(2), nowMs = 0)

        assertFalse(seen.hasRoom(PeerId(1), nowMs = 1))
        assertTrue(seen.hasRoom(PeerId(2), nowMs = 1))
        assertEquals(2, seen.size)
        assertTrue(seen.hasRoom(PeerId(1), nowMs = 30 * 60_000L), "the budget frees with expiry")
    }
}
