package com.yet1other.bit.messaging.runtime

import com.yet1other.bit.common.state.MonotonicClock
import com.yet1other.bit.transport.LinkId
import com.yet1other.bit.transport.LinkRole
import com.yet1other.bit.transport.LinkUpEvent
import com.yet1other.bit.transport.LinkUpPhase
import kotlin.test.Test
import kotlin.test.assertEquals

class TimelineTest {
    private var now = 0L
    private val timeline = Timeline(MonotonicClock { now })

    @Test
    fun linkStepsKeepTheirOwnTimeRoleAndLinkId() {
        now = 100
        timeline.record(Timeline.Phase.Mark)
        timeline.record(LinkUpEvent(LinkId(3), LinkUpPhase.GattReady, LinkRole.Peripheral, atMs = 140))
        now = 200
        timeline.record(Timeline.Phase.LinkUp)

        assertEquals(
            listOf("100:Mark", "140:GattReady/Peripheral/L3", "200:LinkUp"),
            timeline.snapshot().map { it.toString() },
        )
        val step = timeline.snapshot()[1]
        assertEquals(Timeline.Entry(140, Timeline.Phase.GattReady, LinkRole.Peripheral, LinkId(3)), step)
    }

    @Test
    fun anAdvertisementSeenPublishedLateGoesInAtItsTime() {
        // AdvertisementSeen comes with the ConnectStarted it led to, after a LinkDown that happened later.
        now = 500
        timeline.record(Timeline.Phase.LinkDown)
        timeline.record(LinkUpEvent(LinkId(7), LinkUpPhase.AdvertisementSeen, LinkRole.Central, atMs = 420))
        timeline.record(LinkUpEvent(LinkId(7), LinkUpPhase.ConnectStarted, LinkRole.Central, atMs = 600))
        timeline.record(LinkUpEvent(LinkId(7), LinkUpPhase.GattReady, LinkRole.Central, atMs = 900))
        timeline.record(LinkUpEvent(LinkId(7), LinkUpPhase.Ready, LinkRole.Central, atMs = 950))

        assertEquals(
            listOf(
                "420:AdvertisementSeen/Central/L7",
                "500:LinkDown",
                "600:ConnectStarted/Central/L7",
                "900:GattReady/Central/L7",
                "950:LinkReady/Central/L7",
            ),
            timeline.snapshot().map { it.toString() },
        )
    }

    @Test
    fun entriesOfOneTimeKeepTheOrderTheyWereRecordedIn() {
        now = 50
        timeline.record(LinkUpEvent(LinkId(1), LinkUpPhase.Ready, LinkRole.Central, atMs = 50))
        timeline.record(Timeline.Phase.LinkUp)
        timeline.record(Timeline.Phase.SessionUp)
        timeline.record(LinkUpEvent(LinkId(2), LinkUpPhase.ConnectStarted, LinkRole.Central, atMs = 50))

        assertEquals(
            listOf("50:LinkReady/Central/L1", "50:LinkUp", "50:SessionUp", "50:ConnectStarted/Central/L2"),
            timeline.snapshot().map { it.toString() },
        )
    }

    @Test
    fun theOldestEntriesGoWhenFull() {
        val small = Timeline(MonotonicClock { now }, capacity = 3)
        (1L..5L).forEach {
            now = it * 10
            small.record(Timeline.Phase.Resend)
        }
        small.record(LinkUpEvent(LinkId(9), LinkUpPhase.AdvertisementSeen, LinkRole.Central, atMs = 5))

        assertEquals(listOf("30:Resend", "40:Resend", "50:Resend"), small.snapshot().map { it.toString() })
    }
}
