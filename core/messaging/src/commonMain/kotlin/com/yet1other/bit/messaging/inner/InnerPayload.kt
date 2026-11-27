package com.yet1other.bit.messaging.inner

import com.yet1other.bit.common.bytes.Decoded
import com.yet1other.bit.common.bytes.decodeTotal
import com.yet1other.bit.common.bytes.malformed
import com.yet1other.bit.common.bytes.readLongAt
import com.yet1other.bit.common.bytes.toBytes
import com.yet1other.bit.common.bytes.u8
import com.yet1other.bit.mesh.wire.Tlv
import com.yet1other.bit.mesh.wire.Tlv.readAll
import com.yet1other.bit.messaging.MessageId
import kotlinx.io.Buffer
import kotlinx.io.readByteArray

/**
 * Inner payloads (architecture §5.5): a code byte, then TLV. In M2 this is the Noise plaintext; in M1 raw
 * mode it travels as is (ADR-027). M1 has PRIVATE_MESSAGE and DELIVERY_ACK.
 *
 * TLV types (critical ≥ 0x80): PRIVATE_MESSAGE 0x81 messageId(16), 0x82 senderSeq(4), 0x83 sentAt(8),
 * 0x84 text (UTF-8, ≤ 4 096 B), 0x05 replyTo(16, optional); DELIVERY_ACK 0x81 messageIds (16 × 1..32).
 */
sealed interface InnerPayload {
    data class PrivateMessage(
        val messageId: MessageId,
        val senderSeq: Long,
        val sentAtMs: Long,
        val text: String,
        val replyTo: MessageId? = null,
    ) : InnerPayload

    data class DeliveryAck(val messageIds: List<MessageId>) : InnerPayload {
        init {
            require(messageIds.size in 1..MAX_ACK_IDS) { "1..32 ids per ack" }
        }
    }

    companion object {
        const val PRIVATE_MESSAGE = 0x01
        const val DELIVERY_ACK = 0x02
        const val MAX_TEXT_BYTES = 4_096
        const val MAX_ACK_IDS = 32

        private const val T_ID = 0x81
        private const val T_SEQ = 0x82
        private const val T_SENT_AT = 0x83
        private const val T_TEXT = 0x84
        private const val T_REPLY_TO = 0x05
        private const val T_IDS = 0x81

        private val messageLimits = mapOf(T_ID to 16, T_SEQ to 4, T_SENT_AT to 8, T_TEXT to MAX_TEXT_BYTES, T_REPLY_TO to 16)
        private val ackLimits = mapOf(T_IDS to 16 * MAX_ACK_IDS)

        fun encode(payload: InnerPayload): ByteArray = when (payload) {
            is PrivateMessage -> {
                val text = payload.text.encodeToByteArray()
                require(text.size <= MAX_TEXT_BYTES) { "text over $MAX_TEXT_BYTES B" }
                val tlv = Tlv.Writer()
                    .put(T_ID, payload.messageId.toBytes())
                    .put(T_SEQ, payload.senderSeq.toInt().let { byteArrayOf((it ushr 24).toByte(), (it ushr 16).toByte(), (it ushr 8).toByte(), it.toByte()) })
                    .put(T_SENT_AT, payload.sentAtMs.toBytes())
                    .put(T_TEXT, text)
                payload.replyTo?.let { tlv.put(T_REPLY_TO, it.toBytes()) }
                byteArrayOf(PRIVATE_MESSAGE.toByte()) + tlv.toByteArray()
            }
            is DeliveryAck -> {
                val ids = Buffer().apply { payload.messageIds.forEach { write(it.toBytes()) } }.readByteArray()
                byteArrayOf(DELIVERY_ACK.toByte()) + Tlv.Writer().put(T_IDS, ids).toByteArray()
            }
        }

        /** Unknown codes are [Decoded.Malformed]; the caller drops and counts them. */
        fun decode(bytes: ByteArray): Decoded<InnerPayload> = decodeTotal(bytes) {
            when (u8("inner code")) {
                PRIVATE_MESSAGE -> {
                    val fields = readAll(messageLimits)
                    val id = fields.exact(T_ID, 16)
                    val seq = fields.exact(T_SEQ, 4)
                    val sentAt = fields.exact(T_SENT_AT, 8)
                    val text = fields[T_TEXT] ?: malformed("no text")
                    val replyTo = fields[T_REPLY_TO]?.also { if (it.size != 16) malformed("replyTo size") }
                    val textString = text.decodeToString()
                    if (!textString.encodeToByteArray().contentEquals(text)) malformed("text not UTF-8")
                    PrivateMessage(
                        messageId = MessageId.of(id),
                        senderSeq = ((seq[0].toLong() and 0xFF) shl 24) or ((seq[1].toLong() and 0xFF) shl 16) or
                            ((seq[2].toLong() and 0xFF) shl 8) or (seq[3].toLong() and 0xFF),
                        sentAtMs = sentAt.readLongAt(0),
                        text = textString,
                        replyTo = replyTo?.let(MessageId::of),
                    )
                }
                DELIVERY_ACK -> {
                    val ids = readAll(ackLimits)[T_IDS] ?: malformed("no ids")
                    if (ids.isEmpty() || ids.size % 16 != 0) malformed("ids size")
                    DeliveryAck((0 until ids.size / 16).map { MessageId.of(ids.copyOfRange(it * 16, it * 16 + 16)) })
                }
                else -> malformed("inner code")
            }
        }

        private fun Map<Int, ByteArray>.exact(type: Int, size: Int): ByteArray {
            val value = this[type] ?: malformed("missing tlv $type")
            if (value.size != size) malformed("tlv $type size")
            return value
        }
    }
}
