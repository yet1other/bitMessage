package com.yet1other.bit.domain

import com.yet1other.bit.domain.identity.Nickname
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NicknameTest {
    @Test
    fun nicknamesAreTrimmedNotEmptyAndAtMost32Bytes() {
        assertEquals("Ruslan", Nickname.normalize("  Ruslan "))
        assertNull(Nickname.normalize("   "))
        assertEquals("a".repeat(32), Nickname.normalize("a".repeat(32)))
        assertNull(Nickname.normalize("a".repeat(33)))
        assertNull(Nickname.normalize("ж".repeat(17)), "17 Cyrillic letters are 34 bytes")
        assertEquals("ж".repeat(16), Nickname.normalize("ж".repeat(16)))
    }
}
