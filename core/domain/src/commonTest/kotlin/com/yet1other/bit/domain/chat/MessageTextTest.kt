package com.yet1other.bit.domain.chat

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MessageTextTest {
    @Test
    fun blankTextIsNothingToSend() {
        assertNull(MessageText.normalize("  \n "))
    }

    @Test
    fun textIsTrimmedAndLimitedTo4096Bytes() {
        assertEquals("hi", MessageText.normalize("  hi "))
        assertEquals(2_048, MessageText.normalize("é".repeat(2_048))!!.length)
        assertNull(MessageText.normalize("é".repeat(2_048) + "a"), "4 097 bytes")
    }
}
