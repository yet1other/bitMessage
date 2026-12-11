package com.yet1other.bit.mesh.wire

import com.yet1other.bit.transport.PeerId

/**
 * The dedup set of signed broadcasts (review 1.2, finding 1), apart from the directed [SeenSet]. A broadcast has no
 * Noise replay window behind it, so this set alone must refuse a replay for as long as the packet could pass the
 * ±15 min clock check:
 *
 * - **Lifetime** [lifetimeMs] = 30 min (2 × the skew limit) from receipt. A packet accepted at receipt has a
 *   timestamp at most 15 min ahead of our wall clock, so it leaves the window at most 30 min after receipt.
 * - **No eviction of a live entry.** Evicting the oldest (as [SeenSet] does) lets anyone flush the set with valid
 *   broadcasts and then replay a captured one. When the set is full, a new broadcast is refused instead
 *   ([hasRoom] false): a flood can delay broadcasts, never make a replay pass.
 * - **Per-sender budget** [perSender]: one sender (one identity) cannot use more than this, so a single flooder
 *   cannot fill the set and shut others out. Many throwaway identities still can, which is a jam, not a replay.
 *
 * Time is the monotonic clock. Not thread-safe: the router's coroutine owns it.
 */
class BroadcastSeenSet(
    private val capacity: Int = 16_384,
    private val perSender: Int = 1_024,
    private val lifetimeMs: Long = 30 * 60_000L,
) {
    private class Key(val sender: Long, val packetId: Long) {
        override fun equals(other: Any?) = other is Key && sender == other.sender && packetId == other.packetId
        override fun hashCode() = sender.hashCode() * 31 + packetId.hashCode()
    }

    private val seenAt = LinkedHashMap<Key, Long>() // insertion order = age = expiry order (one lifetime)
    private val bySender = HashMap<Long, Int>()

    val size: Int get() = seenAt.size

    fun contains(sender: PeerId, packetId: PacketId, nowMs: Long): Boolean {
        expire(nowMs)
        return seenAt.containsKey(Key(sender.value, packetId.value))
    }

    /** False when the set is full or [sender] used its budget: the broadcast must be dropped, not recorded. */
    fun hasRoom(sender: PeerId, nowMs: Long): Boolean {
        expire(nowMs)
        return seenAt.size < capacity && (bySender[sender.value] ?: 0) < perSender
    }

    /** Records a verified broadcast. The caller checked [contains] and [hasRoom] at the same [nowMs]. */
    fun record(sender: PeerId, packetId: PacketId, nowMs: Long) {
        val key = Key(sender.value, packetId.value)
        if (seenAt.containsKey(key)) return
        seenAt[key] = nowMs
        bySender[sender.value] = (bySender[sender.value] ?: 0) + 1
    }

    private fun expire(nowMs: Long) {
        val iterator = seenAt.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (nowMs - entry.value < lifetimeMs) break
            // Read the entry before removing it: Kotlin/Native invalidates an entry once its map changes.
            val sender = entry.key.sender
            iterator.remove()
            val left = (bySender[sender] ?: 1) - 1
            if (left == 0) bySender.remove(sender) else bySender[sender] = left
        }
    }
}
