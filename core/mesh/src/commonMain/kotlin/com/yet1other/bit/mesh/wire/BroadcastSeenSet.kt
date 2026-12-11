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
 *   cannot fill the set and shut others out.
 * - **Two pools** of [capacity] each (review 1.2, R2): one for senders in range (a Ready link or a session, decided
 *   by the caller), one shared by everyone else. Throwaway identities are not in range, so they can fill only the
 *   shared pool (a jam of strangers' broadcasts, never a replay), and a real neighbour keeps its Live messages.
 *   When a sender leaves range, [leftRange] moves its entries to the shared pool (review 1.2, S2), still kept, so
 *   short links with throwaway hints cannot fill the in-range pool one after another: filling it takes 16 Ready
 *   links at once. The shared pool may then hold more than [capacity]; it refuses until enough entries expire.
 * - **A hard cap on the whole set** [maxSize] = 4 × [capacity] (review 1.2, T1). The moves above have no other
 *   bound: each link loss can move up to [perSender] entries, and the in-range pool is free again for the next short
 *   link. At the cap both pools refuse ([isFull]), which brings back a jam of neighbours too, but only after about
 *   48 short links within 30 min, and memory stays bounded (65 536 entries, a few MB). Still no eviction: no replay.
 *
 * Time is the monotonic clock. Not thread-safe: the router's coroutine owns it.
 */
class BroadcastSeenSet(
    private val capacity: Int = 16_384,
    private val perSender: Int = 1_024,
    private val lifetimeMs: Long = 30 * 60_000L,
    private val maxSize: Int = 4 * capacity,
) {
    init {
        require(maxSize >= 2 * capacity) { "the cap must hold both pools full" }
    }

    private class Key(val sender: Long, val packetId: Long) {
        override fun equals(other: Any?) = other is Key && sender == other.sender && packetId == other.packetId
        override fun hashCode() = sender.hashCode() * 31 + packetId.hashCode()
    }

    private class Seen(val atMs: Long, var inRange: Boolean)

    private val seenAt = LinkedHashMap<Key, Seen>() // insertion order = age = expiry order (one lifetime)
    private val bySender = HashMap<Long, Int>()
    private var inRangeCount = 0

    val size: Int get() = seenAt.size

    fun contains(sender: PeerId, packetId: PacketId, nowMs: Long): Boolean {
        expire(nowMs)
        return seenAt.containsKey(Key(sender.value, packetId.value))
    }

    /**
     * False when [sender]'s pool ([inRange] or shared) is full or [sender] used its budget: the broadcast must be
     * dropped, not recorded.
     */
    fun hasRoom(sender: PeerId, inRange: Boolean, nowMs: Long): Boolean {
        expire(nowMs)
        val pool = if (inRange) inRangeCount else seenAt.size - inRangeCount
        return seenAt.size < maxSize && pool < capacity && (bySender[sender.value] ?: 0) < perSender
    }

    /** True when the whole set is at its hard cap: [hasRoom] is false for every sender in both pools. */
    fun isFull(nowMs: Long): Boolean {
        expire(nowMs)
        return seenAt.size >= maxSize
    }

    /** Records a verified broadcast in the pool [inRange] picks. The caller checked [contains] and [hasRoom]. */
    fun record(sender: PeerId, packetId: PacketId, inRange: Boolean, nowMs: Long) {
        val key = Key(sender.value, packetId.value)
        if (seenAt.containsKey(key)) return
        seenAt[key] = Seen(nowMs, inRange)
        if (inRange) inRangeCount++
        bySender[sender.value] = (bySender[sender.value] ?: 0) + 1
    }

    /** Moves every entry of [senders] (no longer in range) to the shared pool. One pass over the set. */
    fun leftRange(senders: Set<PeerId>) {
        if (senders.isEmpty() || inRangeCount == 0) return
        val values = senders.mapTo(HashSet()) { it.value }
        for ((key, seen) in seenAt) {
            if (seen.inRange && key.sender in values) {
                seen.inRange = false
                inRangeCount--
            }
        }
    }

    private fun expire(nowMs: Long) {
        val iterator = seenAt.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (nowMs - entry.value.atMs < lifetimeMs) break
            // Read the entry before removing it: Kotlin/Native invalidates an entry once its map changes.
            val sender = entry.key.sender
            val wasInRange = entry.value.inRange
            iterator.remove()
            if (wasInRange) inRangeCount--
            val left = (bySender[sender] ?: 1) - 1
            if (left == 0) bySender.remove(sender) else bySender[sender] = left
        }
    }
}
