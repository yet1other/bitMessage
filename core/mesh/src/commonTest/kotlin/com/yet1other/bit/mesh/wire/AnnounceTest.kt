package com.yet1other.bit.mesh.wire

import com.yet1other.bit.common.bytes.Decoded
import com.yet1other.bit.common.bytes.toHex
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull

class AnnounceTest {

    private val noise = ByteArray(32) { 0x11 }
    private val signing = ByteArray(32) { 0x22 }
    private val announce = Announce("Alex", noise, signing, announceSeq = 0x01020304)

    private fun decode(bytes: ByteArray) = Announce.decode(bytes)

    @Test
    fun matchesTheGoldenBytesAndRoundTrips() {
        val bytes = announce.encode()

        val golden = "0104" + "416c6578" + "8220" + "11".repeat(32) + "8320" + "22".repeat(32) + "0404" + "01020304"
        assertEquals(golden, bytes.toHex())
        assertEquals(announce, (decode(bytes) as Decoded.Ok).value)
    }

    @Test
    fun theLargestSequenceIsUnsigned() {
        val max = Announce("A", noise, signing, Announce.MAX_SEQ)

        assertEquals(Announce.MAX_SEQ, (decode(max.encode()) as Decoded.Ok).value.announceSeq)
    }

    @Test
    fun aNicknameOf32BytesPassesAnd33AreRejected() {
        val n32 = "é".repeat(16) // 2 bytes each
        assertEquals(n32, (decode(Announce(n32, noise, signing, 1).encode()) as Decoded.Ok).value.nickname)

        assertFailsWith<IllegalArgumentException> { Announce(n32 + "a", noise, signing, 1) }
        val wire33 = withTlv(Announce.NICKNAME, ByteArray(33) { 'a'.code.toByte() })
        assertIs<Decoded.Malformed>(decode(wire33))
    }

    @Test
    fun aNicknameThatIsNotUtf8IsMalformed() {
        assertIs<Decoded.Malformed>(decode(withTlv(Announce.NICKNAME, byteArrayOf(0xC3.toByte()))))
    }

    @Test
    fun aMissingCriticalKeyIsMalformed() {
        val noSigning = Tlv.Writer().put(Announce.NICKNAME, "A".encodeToByteArray())
            .put(Announce.NOISE_STATIC_KEY, noise).put(Announce.ANNOUNCE_SEQ, ByteArray(4)).toByteArray()
        val noNoise = Tlv.Writer().put(Announce.SIGNING_KEY, signing).toByteArray()

        assertEquals(Decoded.Malformed("missing signing key"), decode(noSigning))
        assertEquals(Decoded.Malformed("missing noise static key"), decode(noNoise))
    }

    @Test
    fun theOptionalFieldsMayBeAbsent() {
        val bare = Tlv.Writer().put(Announce.NOISE_STATIC_KEY, noise).put(Announce.SIGNING_KEY, signing).toByteArray()

        val decoded = (decode(bare) as Decoded.Ok).value
        assertNull(decoded.nickname)
        assertNull(decoded.announceSeq)
    }

    @Test
    fun aKeyOfTheWrongSizeIsMalformed() {
        val shortKey = Tlv.Writer().put(Announce.NOISE_STATIC_KEY, ByteArray(31))
            .put(Announce.SIGNING_KEY, signing).toByteArray()
        val longSeq = withTlv(Announce.ANNOUNCE_SEQ, ByteArray(5))
        val shortSeq = Tlv.Writer().put(Announce.NOISE_STATIC_KEY, noise).put(Announce.SIGNING_KEY, signing)
            .put(Announce.ANNOUNCE_SEQ, ByteArray(3)).toByteArray()

        assertIs<Decoded.Malformed>(decode(shortKey))
        assertIs<Decoded.Malformed>(decode(longSeq))
        assertIs<Decoded.Malformed>(decode(shortSeq))
    }

    @Test
    fun aDuplicateTlvIsMalformed() {
        val twice = announce.encode() + Tlv.Writer().put(Announce.SIGNING_KEY, signing).toByteArray()

        assertIs<Decoded.Malformed>(decode(twice))
    }

    @Test
    fun unknownOptionalTypesAreSkippedAndUnknownCriticalOnesRejected() {
        val optional = announce.encode() + Tlv.Writer().put(0x05, byteArrayOf(1, 2)).toByteArray()
        val critical = announce.encode() + Tlv.Writer().put(0x84, byteArrayOf(1)).toByteArray()

        assertEquals(announce, (decode(optional) as Decoded.Ok).value)
        assertIs<Decoded.Malformed>(decode(critical))
    }

    /** The two keys plus one extra TLV of [type] (which is not one of the keys). */
    private fun withTlv(type: Int, value: ByteArray) = Tlv.Writer().put(Announce.NOISE_STATIC_KEY, noise)
        .put(Announce.SIGNING_KEY, signing).put(type, value).toByteArray()
}
