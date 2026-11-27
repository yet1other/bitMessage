package com.yet1other.bit.common.state

import kotlin.time.Clock
import kotlin.time.TimeSource

/** Time for timers, backoff and timeouts. Tests use a virtual clock. */
fun interface MonotonicClock {
    fun nowMs(): Long
}

/** Wall time: only for timestamps shown to people and carried on the wire. */
fun interface WallClock {
    fun nowEpochMs(): Long
}

/** Random bytes as an input (architecture §8.4), so tests can fix them. */
fun interface RandomBytes {
    fun next(size: Int): ByteArray
}

object SystemClocks {
    private val start = TimeSource.Monotonic.markNow()

    val monotonic = MonotonicClock { start.elapsedNow().inWholeMilliseconds }
    val wall = WallClock { Clock.System.now().toEpochMilliseconds() }
}
