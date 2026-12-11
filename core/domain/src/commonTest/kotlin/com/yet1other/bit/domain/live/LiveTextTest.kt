package com.yet1other.bit.domain.live

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LiveTextTest {
    @Test
    fun liveTextIsTrimmedNotEmptyAndAtMost500Bytes() {
        assertEquals("hi all", LiveText.normalize("  hi all "))
        assertNull(LiveText.normalize("  "))
        assertEquals("a".repeat(500), LiveText.normalize("a".repeat(500)))
        assertNull(LiveText.normalize("a".repeat(501)))
        assertNull(LiveText.normalize("ж".repeat(251)), "251 Cyrillic letters are 502 bytes")
        assertEquals("ж".repeat(250), LiveText.normalize("ж".repeat(250)))
    }
}
