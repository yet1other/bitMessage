package com.yet1other.bit.mesh.wire

import com.yet1other.bit.common.bytes.Decoded
import com.yet1other.bit.common.bytes.hexToBytes
import com.yet1other.bit.common.bytes.toHex
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs

class TlvTest {

    private val limits = mapOf(0x81 to 16, 0x02 to 300)

    @Test
    fun shortAndTwoByteLengthsMatchTheGoldenBytes() {
        val bytes = Tlv.Writer().put(0x81, ByteArray(3) { 7 }).put(0x02, ByteArray(200)).toByteArray()

        assertEquals("8103070707" + "02c801", bytes.copyOf(8).toHex())
        val decoded = (Tlv.decode(bytes, limits) as Decoded.Ok).value
        assertContentEquals(ByteArray(3) { 7 }, decoded[0x81])
        assertEquals(200, decoded[0x02]!!.size)
    }

    @Test
    fun unknownOptionalTypesAreSkipped() {
        val bytes = Tlv.Writer().put(0x81, byteArrayOf(1)).put(0x05, byteArrayOf(9, 9)).toByteArray()

        assertEquals(setOf(0x81), (Tlv.decode(bytes, limits) as Decoded.Ok).value.keys)
    }

    @Test
    fun unknownCriticalTypesRejectThePayload() {
        val bytes = Tlv.Writer().put(0x81, byteArrayOf(1)).put(0x85, byteArrayOf(9)).toByteArray()

        assertIs<Decoded.Malformed>(Tlv.decode(bytes, limits))
    }

    @Test
    fun duplicatesRejectThePayload() {
        val bytes = Tlv.Writer().put(0x81, byteArrayOf(1)).put(0x81, byteArrayOf(2)).toByteArray()

        assertIs<Decoded.Malformed>(Tlv.decode(bytes, limits))
    }

    @Test
    fun valuesOverTheirMaximumAreRejected() {
        val bytes = Tlv.Writer().put(0x81, ByteArray(17)).toByteArray()

        assertIs<Decoded.Malformed>(Tlv.decode(bytes, limits))
    }

    @Test
    fun aLengthLongerThanTheInputIsMalformed() {
        assertIs<Decoded.Malformed>(Tlv.decode("8110aa".hexToBytes(), limits))
        assertIs<Decoded.Malformed>(Tlv.decode("02ff".hexToBytes(), limits), "cut LEB128")
        assertIs<Decoded.Malformed>(Tlv.decode("028000".hexToBytes(), limits), "non-minimal LEB128")
    }

    @Test
    fun randomBytesNeverThrow() {
        val random = Random(99)
        repeat(20_000) { Tlv.decode(random.nextBytes(random.nextInt(0, 40)), limits) }
    }
}
