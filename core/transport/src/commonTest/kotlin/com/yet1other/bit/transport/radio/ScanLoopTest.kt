package com.yet1other.bit.transport.radio

import com.yet1other.bit.common.state.MonotonicClock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ScanLoopTest {

    /** The platform scanner as Android behaves: a start while a scan runs is refused and counts for nothing. */
    private class Platform(private val test: TestScope) {
        var scanning = false
        val starts = mutableListOf<Long>()
        val refused = mutableListOf<Long>()

        val loop = ScanLoop(
            scope = test.backgroundScope,
            clock = MonotonicClock { test.currentTime },
            startEngine = {
                if (scanning) refused += test.currentTime else starts += test.currentTime
                scanning = true
            },
            stopEngine = { scanning = false },
        )

        fun at(timeMs: Long) {
            test.advanceTimeBy(timeMs - test.currentTime)
            test.runCurrent()
        }

        /** Four starts, at 0, 1, 2 and 3 s: the limit is used up until 30 s. */
        fun useUpTheLimit() = repeat(4) {
            at(it * 1_000L)
            loop.start()
            test.runCurrent()
        }
    }

    @Test
    fun theFifthStartIn30SecondsWaitsForTheExactEdge() = runTest {
        val p = Platform(this)
        p.useUpTheLimit()
        p.at(4_000)
        p.loop.start()

        p.at(29_999)
        assertEquals(listOf(0L, 1_000, 2_000, 3_000), p.starts)
        assertTrue(p.scanning, "the old scan goes on while the restart waits")

        p.at(30_000)
        assertEquals(listOf(0L, 1_000, 2_000, 3_000, 30_000), p.starts)
        assertEquals(emptyList(), p.refused, "each restart stops the running scan first")
    }

    @Test
    fun aStartAtTheEdgeOfTheWindowDoesNotWait() = runTest {
        val p = Platform(this)
        p.useUpTheLimit()
        p.at(30_000)

        p.loop.start()
        runCurrent()

        assertEquals(30_000L, p.starts.last())
    }

    @Test
    fun severalRequestsDuringOneDelayMakeOneStart() = runTest {
        val p = Platform(this)
        p.useUpTheLimit()
        for (t in 4_000L..20_000L step 2_000) {
            p.at(t)
            p.loop.start()
        }

        p.at(100_000)

        assertEquals(listOf(0L, 1_000, 2_000, 3_000, 30_000), p.starts)
    }

    @Test
    fun stopCancelsADelayedStart() = runTest {
        val p = Platform(this)
        p.useUpTheLimit()
        p.at(4_000)
        p.loop.start()
        p.at(5_000)

        p.loop.stop()
        runCurrent()
        assertFalse(p.scanning)

        p.at(100_000)
        assertEquals(4, p.starts.size)
        assertFalse(p.scanning)
    }

    @Test
    fun theHistoryOutlivesStop() = runTest {
        val p = Platform(this)
        p.useUpTheLimit()
        p.at(4_000)
        p.loop.stop()
        p.at(5_000)

        p.loop.start()

        p.at(29_999)
        assertFalse(p.scanning)
        p.at(30_000)
        assertTrue(p.scanning)
    }

    @Test
    fun aStartRightAfterAStopLeavesTheScanRunning() = runTest {
        val p = Platform(this)
        p.loop.start()
        p.at(10_000)

        p.loop.stop()
        p.loop.start()
        p.at(11_000)

        assertTrue(p.scanning)
        assertEquals(listOf(0L, 10_000), p.starts)
    }

    @Test
    fun aStopRightAfterAStartWaitsUntilAndroidRegisteredTheScan() = runTest {
        val p = Platform(this)
        p.loop.start()
        runCurrent()

        p.loop.stop()
        p.at(499)
        assertTrue(p.scanning)
        p.at(500)
        assertFalse(p.scanning)
    }

    @Test
    fun aRunningScanIsRefreshedBeforeAndroidMakesItOpportunistic() = runTest {
        val p = Platform(this)
        p.loop.start()

        p.at(60 * 60_000)

        assertEquals(3, p.starts.size)
        assertTrue(p.starts.zipWithNext { a, b -> b - a }.all { it < 30 * 60_000 })
        assertEquals(emptyList(), p.refused)
    }
}
