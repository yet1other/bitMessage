package com.yet1other.bit.protocol

import com.yet1other.bit.mesh.wire.MeshPacket
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WireTest {

    @Test
    fun paddingFillsThePacketToTheNextSize() {
        for ((inner, packet) in listOf(0 to 256, 192 to 256, 193 to 512, 448 to 512, 449 to 1_024, 960 to 1_024)) {
            val (plaintext, padded) = TransportPadding.pad(ByteArray(inner) { 7 })
            val size = MeshPacket.DIRECTED_HEADER + 8 + plaintext.size + 16
            assertEquals(packet, size, "inner $inner")
            assertEquals(size - TransportPadding.OVERHEAD != inner, padded)
            assertContentEquals(ByteArray(inner) { 7 }, TransportPadding.unpad(plaintext))
        }
    }

    @Test
    fun aPayloadTooLargeForOnePacketIsNotPadded() {
        val (plaintext, padded) = TransportPadding.pad(ByteArray(961))
        assertFalse(padded)
        assertEquals(963, plaintext.size)
        assertNull(TransportPadding.unpad(byteArrayOf(0, 5, 1)), "length past the end")
        assertNull(TransportPadding.unpad(byteArrayOf(0)))
    }

    @Test
    fun handshakePayloadRoundTripsAndRejectsBadFields() {
        val payload = HandshakePayload(1, ByteArray(32) { 1 }, ByteArray(64) { 2 })
        val decoded = HandshakePayload.decode(payload.encode())!!
        assertEquals(1, decoded.protocolVersion)
        assertContentEquals(payload.signingKey, decoded.signingKey)
        assertContentEquals(payload.bindSignature, decoded.bindSignature)

        assertNull(HandshakePayload.decode(ByteArray(0)), "empty (message 1 payload is not an identity)")
        assertNull(HandshakePayload.decode(HandshakePayload(1, ByteArray(31), ByteArray(64)).encode()), "short key")
        val unknownCritical = payload.encode() + byteArrayOf(0x90.toByte(), 1, 0)
        assertNull(HandshakePayload.decode(unknownCritical), "unknown critical TLV")
        val unknownOptional = payload.encode() + byteArrayOf(0x10, 1, 0)
        assertTrue(HandshakePayload.decode(unknownOptional) != null, "unknown optional TLV is skipped")
    }
}
