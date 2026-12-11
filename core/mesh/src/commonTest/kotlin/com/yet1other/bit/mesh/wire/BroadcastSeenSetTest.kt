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
        seen.record(PeerId(1), PacketId(9), inRange = false, nowMs = 0)

        assertTrue(seen.contains(PeerId(1), PacketId(9), nowMs = 30 * 60_000L - 1))
        assertFalse(seen.contains(PeerId(1), PacketId(9), nowMs = 30 * 60_000L))
    }

    @Test
    fun aFullSetRefusesInsteadOfEvicting() {
        val seen = BroadcastSeenSet(capacity = 3, perSender = 3)
        repeat(3) { seen.record(PeerId(it.toLong()), PacketId(1), inRange = false, nowMs = 0) }

        assertFalse(seen.hasRoom(PeerId(7), inRange = false, nowMs = 1))
        assertTrue(seen.contains(PeerId(0), PacketId(1), nowMs = 1), "the oldest entry stays")
        assertTrue(seen.hasRoom(PeerId(7), inRange = false, nowMs = 30 * 60_000L), "room again once entries expire")
    }

    @Test
    fun aSenderOverItsBudgetIsRefusedAndOthersAreNot() {
        val seen = BroadcastSeenSet(capacity = 10, perSender = 2)
        seen.record(PeerId(1), PacketId(1), inRange = false, nowMs = 0)
        seen.record(PeerId(1), PacketId(2), inRange = false, nowMs = 0)

        assertFalse(seen.hasRoom(PeerId(1), inRange = false, nowMs = 1))
        assertTrue(seen.hasRoom(PeerId(2), inRange = false, nowMs = 1))
        assertEquals(2, seen.size)
        assertTrue(seen.hasRoom(PeerId(1), inRange = false, nowMs = 30 * 60_000L), "the budget frees with expiry")
    }

    @Test
    fun theInRangePoolIsApartFromTheSharedOne() {
        val seen = BroadcastSeenSet(capacity = 2, perSender = 2)
        seen.record(PeerId(1), PacketId(1), inRange = false, nowMs = 0)
        seen.record(PeerId(2), PacketId(1), inRange = false, nowMs = 0)

        assertFalse(seen.hasRoom(PeerId(3), inRange = false, nowMs = 1), "the shared pool is full")
        assertTrue(seen.hasRoom(PeerId(3), inRange = true, nowMs = 1), "a neighbour still has room")
        seen.record(PeerId(3), PacketId(1), inRange = true, nowMs = 1)
        seen.record(PeerId(4), PacketId(1), inRange = true, nowMs = 1)
        assertFalse(seen.hasRoom(PeerId(5), inRange = true, nowMs = 2), "the in-range pool has its own cap")
        assertTrue(seen.hasRoom(PeerId(5), inRange = true, nowMs = 30 * 60_000L + 1), "the in-range pool frees with expiry")
    }

    @Test
    fun aSenderInRangeIsStillBoundedByItsBudget() {
        val seen = BroadcastSeenSet(capacity = 10, perSender = 2)
        seen.record(PeerId(1), PacketId(1), inRange = true, nowMs = 0)
        seen.record(PeerId(1), PacketId(2), inRange = true, nowMs = 0)

        assertFalse(seen.hasRoom(PeerId(1), inRange = true, nowMs = 1))
        assertTrue(seen.hasRoom(PeerId(2), inRange = true, nowMs = 1))
    }

    @Test
    fun aSenderThatLeftRangeMovesToTheSharedPoolAndIsStillKept() {
        val seen = BroadcastSeenSet(capacity = 2, perSender = 4)
        seen.record(PeerId(1), PacketId(1), inRange = true, nowMs = 0)
        seen.record(PeerId(1), PacketId(2), inRange = true, nowMs = 0)
        assertFalse(seen.hasRoom(PeerId(2), inRange = true, nowMs = 1))

        seen.leftRange(setOf(PeerId(1)))

        assertTrue(seen.hasRoom(PeerId(2), inRange = true, nowMs = 1), "the in-range pool is free")
        assertFalse(seen.hasRoom(PeerId(2), inRange = false, nowMs = 1), "the shared pool took the entries")
        assertTrue(seen.contains(PeerId(1), PacketId(1), nowMs = 1), "still kept: a replay is a duplicate")
    }

    @Test
    fun aSenderBackInRangeRecordsIntoTheInRangePoolAgain() {
        val seen = BroadcastSeenSet(capacity = 2, perSender = 4)
        seen.record(PeerId(1), PacketId(1), inRange = true, nowMs = 0)
        seen.leftRange(setOf(PeerId(1)))
        seen.record(PeerId(1), PacketId(2), inRange = true, nowMs = 1)
        seen.record(PeerId(1), PacketId(3), inRange = true, nowMs = 1)

        assertFalse(seen.hasRoom(PeerId(2), inRange = true, nowMs = 2), "two new entries in the in-range pool")
        assertTrue(seen.hasRoom(PeerId(2), inRange = false, nowMs = 2), "one moved entry in the shared pool")
        assertTrue(seen.hasRoom(PeerId(2), inRange = true, nowMs = 30 * 60_000L + 2), "the count drops on expiry")
    }

    @Test
    fun movesIntoTheSharedPoolStopAtTheHardCapOfTheWholeSet() {
        // Review 1.2, T1: each sender that leaves range moves its entries to the shared pool; the set stops at maxSize.
        val seen = BroadcastSeenSet(capacity = 2, perSender = 2, maxSize = 4)
        for (s in 1L..2L) {
            seen.record(PeerId(s), PacketId(1), inRange = true, nowMs = 0)
            seen.record(PeerId(s), PacketId(2), inRange = true, nowMs = 0)
            seen.leftRange(setOf(PeerId(s)))
        }
        assertEquals(4, seen.size)
        assertTrue(seen.isFull(nowMs = 1))
        assertFalse(seen.hasRoom(PeerId(9), inRange = true, nowMs = 1), "the in-range pool is empty, but the set is full")
        assertFalse(seen.hasRoom(PeerId(9), inRange = false, nowMs = 1))
        assertTrue(seen.contains(PeerId(1), PacketId(1), nowMs = 1), "nothing evicted: a replay is a duplicate")
        assertFalse(seen.isFull(nowMs = 30 * 60_000L), "free again once the entries expire")
    }
}
