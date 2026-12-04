package com.yet1other.bit.transport.radio

import com.yet1other.bit.common.state.MonotonicClock
import kotlin.test.Test
import kotlin.test.assertEquals

class SightingsTest {

    private var now = 0L
    private val sightings = Sightings(MonotonicClock { now })
    private val ref = RadioDeviceRef.Remote("remote")

    private fun advertisementAt(ms: Long): List<RadioEvent> {
        now = ms
        return sightings.onAdvertisement(ref)
    }

    @Test
    fun theFirstAdvertisementAfterALossIsReportedBeforeTheThrottle() {
        assertEquals(listOf(RadioEvent.Advertised(ref, 0), RadioEvent.Discovered(ref)), advertisementAt(0))

        sightings.onLinkLost(ref)

        assertEquals(listOf<RadioEvent>(RadioEvent.Advertised(ref, 100)), advertisementAt(100))
        assertEquals(emptyList(), advertisementAt(1_999))
    }

    @Test
    fun theLossOfAnotherDeviceDoesNotMakeThisOneFirstAgain() {
        advertisementAt(0)

        sightings.onLinkLost(RadioDeviceRef.Remote("other"))
        assertEquals(emptyList(), advertisementAt(100))

        // A lost session may have been this device.
        sightings.onLinkLost(RadioDeviceRef.Session("session"))
        assertEquals(listOf<RadioEvent>(RadioEvent.Advertised(ref, 200)), advertisementAt(200))
    }

    @Test
    fun discoveredIsStillThrottledToOnePer2SecondsAndDevice() {
        advertisementAt(0)

        assertEquals(emptyList(), advertisementAt(1_999))
        assertEquals(listOf<RadioEvent>(RadioEvent.Discovered(ref)), advertisementAt(2_000))
    }
}
