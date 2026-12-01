package com.yet1other.bit.messaging.runtime

import com.yet1other.bit.common.state.MonotonicClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * The phases of a recovery, for the device tests and the simulations (no identifiers, architecture §9.2):
 * a link drop detected, a link Ready again, a Noise session Established or gone, the first resend of a message.
 * Bounded; times are the monotonic clock in ms.
 */
class Timeline(private val clock: MonotonicClock, private val capacity: Int = 200) {
    /** [Mark]: a device-test disruption starts now (debug tools). */
    enum class Phase { Mark, LinkDown, LinkUp, SessionDown, SessionUp, Resend }

    data class Entry(val atMs: Long, val phase: Phase) {
        override fun toString() = "$atMs:$phase"
    }

    private val entries = MutableStateFlow(emptyList<Entry>())

    fun record(phase: Phase) {
        val entry = Entry(clock.nowMs(), phase)
        entries.update { (it + entry).takeLast(capacity) }
    }

    fun snapshot(): List<Entry> = entries.value
}
