package com.yet1other.bit.mesh.wire

import com.yet1other.bit.transport.PeerId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SeenSetTest {

    @Test
    fun aPairIsNewOnceThenADuplicate() {
        val seen = SeenSet()

        assertTrue(seen.firstSeen(PeerId(1), PacketId(9), nowMs = 0))
        assertFalse(seen.firstSeen(PeerId(1), PacketId(9), nowMs = 1))
        assertTrue(seen.firstSeen(PeerId(2), PacketId(9), nowMs = 1), "same packet id from another sender")
    }

    @Test
    fun entriesExpireAfter15Minutes() {
        val seen = SeenSet()
        seen.firstSeen(PeerId(1), PacketId(9), nowMs = 0)

        assertFalse(seen.firstSeen(PeerId(1), PacketId(9), nowMs = 15 * 60_000L - 1))
        assertTrue(seen.firstSeen(PeerId(1), PacketId(9), nowMs = 15 * 60_000L))
    }

    @Test
    fun capacityEvictsTheOldest() {
        val seen = SeenSet(capacity = 3)
        (1L..4L).forEach { seen.firstSeen(PeerId(1), PacketId(it), nowMs = it) }

        assertEquals(3, seen.size)
        assertTrue(seen.firstSeen(PeerId(1), PacketId(1), nowMs = 5), "the oldest was evicted")
        assertFalse(seen.firstSeen(PeerId(1), PacketId(4), nowMs = 5))
    }

    @Test
    fun containsRecordsNothingAndExpires() {
        val seen = SeenSet()

        assertFalse(seen.contains(PeerId(1), PacketId(9), nowMs = 0))
        assertTrue(seen.firstSeen(PeerId(1), PacketId(9), nowMs = 0), "contains did not record it")
        assertTrue(seen.contains(PeerId(1), PacketId(9), nowMs = 1))
        assertFalse(seen.contains(PeerId(1), PacketId(9), nowMs = 15 * 60_000L))
    }
}
