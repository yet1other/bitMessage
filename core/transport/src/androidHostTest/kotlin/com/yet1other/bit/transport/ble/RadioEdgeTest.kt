package com.yet1other.bit.transport.ble

import com.yet1other.bit.common.state.MonotonicClock
import com.yet1other.bit.transport.radio.RadioDeviceRef
import com.yet1other.bit.transport.radio.RadioEvent
import com.yet1other.bit.transport.radio.WriteResult
import dev.bluefalcon.core.CharacteristicWriteCapability
import dev.bluefalcon.core.CharacteristicWriteKey
import dev.bluefalcon.core.CharacteristicWriteType
import dev.bluefalcon.peripheral.GattCharacteristicId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * BlueFalconRadio at the edge to the platform: how long one segment may wait (review 2026-12-09, finding 4).
 * Same Blue Falcon 3.8.1 model as [RelaunchRecoveryTest].
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RadioEdgeTest {

    private val remote = RadioDeviceRef.Remote(FakeEngine.REMOTE)
    private val writeKey = CharacteristicWriteKey(FakeEngine.REMOTE, CharacteristicWriteType.WithoutResponse)

    // --- finding 4: one segment waits at most the budget, not 20 x 5 s -------------------------------------

    @Test
    fun aBackpressuredCentralWriteGivesUpWithinTheBudget() = runTest {
        val phone = readyCentral()
        phone.engine.backpressured = true
        phone.engine.characteristicWriteCapabilities.value = mapOf(writeKey to CharacteristicWriteCapability(182, ready = false, supported = true))

        val startedAt = currentTime
        val result = phone.radio.write(remote, ByteArray(10))
        val waited = currentTime - startedAt
        advanceTimeBy(100)

        // Before: 20 waits of 5 s, so 100 s for one segment while the hop-ack and silence timers had long fired.
        assertEquals(WriteResult.Failed("backpressured"), result)
        assertTrue(waited in BUDGET_RANGE, "gave up after $waited ms")
        assertTrue(phone.events.any { it is RadioEvent.Disconnected && it.ref == remote }, "the stuck connection is still up")
    }

    @Test
    fun aCentralWriteThatGetsReadyInsideTheBudgetIsSent() = runTest {
        val phone = readyCentral()
        phone.engine.backpressured = true
        phone.engine.characteristicWriteCapabilities.value = mapOf(writeKey to CharacteristicWriteCapability(182, ready = false, supported = true))
        backgroundScope.launch {
            delay(3_000)
            phone.engine.backpressured = false
            phone.engine.characteristicWriteCapabilities.value = mapOf(writeKey to CharacteristicWriteCapability(182, ready = true, supported = true))
        }

        val result = phone.radio.write(remote, ByteArray(10))

        assertEquals(WriteResult.Sent, result)
        assertFalse(phone.events.any { it is RadioEvent.Disconnected }, "${phone.events}")
    }

    @Test
    fun aBusyNotifyGivesUpWithinTheBudget() = runTest {
        val clock = MonotonicClock { currentTime }
        val server = FakeServer()
        val engine = FakeEngine(backgroundScope, clock::nowMs).apply { peripherals.value = emptySet() }
        val radio = BlueFalconRadio(engine, server, backgroundScope, engineDiscoversOnConnect = true, clock = clock)
        val events = ArrayList<RadioEvent>()
        backgroundScope.launch { radio.events.collect { events += it } }
        radio.startAdvertising()
        advanceTimeBy(100)
        val session = server.accept(ADDRESS)
        session.subscriptions.value = setOf(GattCharacteristicId(GattProfile.TX))
        advanceTimeBy(100)
        assertTrue(events.any { it is RadioEvent.PeripheralReady }, "$events")
        session.busy = true // readiness never changes

        val startedAt = currentTime
        val result = radio.write(RadioDeviceRef.Session(ADDRESS), ByteArray(10))
        val waited = currentTime - startedAt
        advanceTimeBy(100)

        // Before: 20 waits of 5 s, 100 s.
        assertEquals(WriteResult.Failed("busy"), result)
        assertTrue(waited in BUDGET_RANGE, "gave up after $waited ms")
        assertFalse(session.connected, "the congested central is still connected")
    }

    // --- the phone ---------------------------------------------------------------------------------------------

    private class Central(test: TestScope) {
        private val clock = MonotonicClock { test.currentTime }
        val engine = FakeEngine(test.backgroundScope, clock::nowMs).apply { appRunning = true }
        val radio = BlueFalconRadio(engine, FakeServer(), test.backgroundScope, engineDiscoversOnConnect = true, clock = clock)
        val events = ArrayList<RadioEvent>()

        init {
            test.backgroundScope.launch { radio.events.collect { events += it } }
            test.runCurrent()
        }
    }

    /** Our phone as a central with its connection to [FakeEngine.REMOTE] set up (CentralReady out). */
    private fun TestScope.readyCentral(): Central {
        val phone = Central(this)
        phone.radio.connect(remote)
        advanceTimeBy(2_000)
        check(phone.events.any { it is RadioEvent.CentralReady }) { "${phone.events}" }
        return phone
    }

    private companion object {
        const val ADDRESS = "42:2C:2E:34:23:6A"

        /** The review's 5-10 s; BlueFalconRadio.WRITE_WAIT_BUDGET_MS is 8 s. */
        val BUDGET_RANGE = 5_000L..10_000L
    }
}
