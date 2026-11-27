package com.yet1other.bit.messaging.inner

import com.yet1other.bit.common.bytes.Decoded
import com.yet1other.bit.common.bytes.toHex
import com.yet1other.bit.messaging.MessageId
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

class InnerPayloadTest {

    private val id = MessageId(0x0102030405060708, 0x090A0B0C0D0E0F10)

    @Test
    fun privateMessageMatchesTheGoldenBytes() {
        val message = InnerPayload.PrivateMessage(id, senderSeq = 3, sentAtMs = 0x0102, text = "hi")
        val bytes = InnerPayload.encode(message)

        assertEquals(
            "01" + "8110" + "0102030405060708090a0b0c0d0e0f10" + "820400000003" + "83080000000000000102" + "84026869",
            bytes.toHex(),
        )
        assertEquals(message, (InnerPayload.decode(bytes) as Decoded.Ok).value)
    }

    @Test
    fun deliveryAckCarriesUpTo32Ids() {
        val ids = (1..32).map { MessageId(it.toLong(), -it.toLong()) }
        val bytes = InnerPayload.encode(InnerPayload.DeliveryAck(ids))

        assertEquals(1 + 1 + 2 + 32 * 16, bytes.size)
        assertEquals(InnerPayload.DeliveryAck(ids), (InnerPayload.decode(bytes) as Decoded.Ok).value)
        assertFailsWith<IllegalArgumentException> { InnerPayload.DeliveryAck(ids + id) }
    }

    @Test
    fun a4096ByteTextFitsAndOneByteMoreIsRejected() {
        val text = "é".repeat(2_048) // 4 096 bytes
        val bytes = InnerPayload.encode(InnerPayload.PrivateMessage(id, 1, 1, text))

        val decoded = (InnerPayload.decode(bytes) as Decoded.Ok).value as InnerPayload.PrivateMessage
        assertEquals(text, decoded.text)
        assertFailsWith<IllegalArgumentException> { InnerPayload.encode(InnerPayload.PrivateMessage(id, 1, 1, text + "a")) }
    }

    @Test
    fun missingFieldsAndUnknownCodesAreMalformed() {
        val ok = InnerPayload.encode(InnerPayload.PrivateMessage(id, 1, 1, "x"))

        assertIs<Decoded.Malformed>(InnerPayload.decode(ok.copyOf(20)), "cut")
        assertIs<Decoded.Malformed>(InnerPayload.decode(byteArrayOf(0x09)), "unknown code")
        assertIs<Decoded.Malformed>(InnerPayload.decode(byteArrayOf(0x02, 0x81.toByte(), 0x03, 1, 2, 3)), "ids not 16·n")
        assertIs<Decoded.Malformed>(InnerPayload.decode(byteArrayOf(0x01, 0x84.toByte(), 0x01, 0x41)), "no id")
        assertIs<Decoded.Malformed>(InnerPayload.decode(ByteArray(0)))
    }

    @Test
    fun randomBytesNeverThrow() {
        val random = Random(5)
        repeat(20_000) {
            val bytes = random.nextBytes(random.nextInt(0, 60))
            if (bytes.isNotEmpty()) bytes[0] = (1 + random.nextInt(2)).toByte()
            InnerPayload.decode(bytes)
        }
    }
}
