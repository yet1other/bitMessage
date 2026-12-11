package com.yet1other.bit.mesh.wire

import com.yet1other.bit.common.bytes.Decoded
import com.yet1other.bit.common.bytes.decodeTotal
import com.yet1other.bit.common.bytes.malformed
import com.yet1other.bit.mesh.wire.Tlv.readAll

/**
 * The payload of an ANNOUNCE packet (architecture §5.5, ADR-018): who the sender is, signed by the sender.
 * No neighbor lists, capabilities, status text or avatar (ADR-018).
 *
 * TLV: 0x01 nickname (≤ 32 B UTF-8), 0x82 noiseStaticKey (32), 0x83 signingKey (32), 0x04 announceSeq (4,
 * unsigned big-endian). The critical keys are required. The nickname and the sequence carry optional numbers, so
 * v1 decodes an announce without them (null) and leaves the meaning of a missing one to the messaging layer;
 * [encode] always writes both.
 */
class Announce(
    val nickname: String?,
    val noiseStaticKey: ByteArray,
    val signingKey: ByteArray,
    /** 0..2^32-1. */
    val announceSeq: Long?,
) : SignedBroadcast {
    override val type: PacketType get() = PacketType.Announce

    init {
        require(nickname == null || nickname.encodeToByteArray().size <= MAX_NICKNAME_BYTES) { "nickname over $MAX_NICKNAME_BYTES B" }
        require(noiseStaticKey.size == KEY_SIZE) { "noise static key is $KEY_SIZE bytes" }
        require(signingKey.size == KEY_SIZE) { "signing key is $KEY_SIZE bytes" }
        require(announceSeq == null || announceSeq in 0..MAX_SEQ) { "announce seq is 4 bytes unsigned" }
    }

    override fun encode(): ByteArray = Tlv.Writer().apply {
        nickname?.let { put(NICKNAME, it.encodeToByteArray()) }
        put(NOISE_STATIC_KEY, noiseStaticKey)
        put(SIGNING_KEY, signingKey)
        announceSeq?.let { seq -> put(ANNOUNCE_SEQ, ByteArray(4) { i -> (seq ushr (24 - 8 * i)).toByte() }) }
    }.toByteArray()

    override fun equals(other: Any?): Boolean =
        other is Announce && nickname == other.nickname && noiseStaticKey.contentEquals(other.noiseStaticKey) &&
            signingKey.contentEquals(other.signingKey) && announceSeq == other.announceSeq

    override fun hashCode(): Int = signingKey.contentHashCode()

    /** No key bytes: logs may print it. */
    override fun toString(): String = "Announce(nickname=${nickname?.length}, seq=$announceSeq)"

    companion object {
        const val NICKNAME = 0x01
        const val NOISE_STATIC_KEY = 0x82
        const val SIGNING_KEY = 0x83
        const val ANNOUNCE_SEQ = 0x04

        const val MAX_NICKNAME_BYTES = 32
        const val KEY_SIZE = 32
        const val MAX_SEQ = 0xFFFF_FFFFL

        private val LIMITS = mapOf(
            NICKNAME to MAX_NICKNAME_BYTES,
            NOISE_STATIC_KEY to KEY_SIZE,
            SIGNING_KEY to KEY_SIZE,
            ANNOUNCE_SEQ to 4,
        )

        fun decode(bytes: ByteArray): Decoded<Announce> = decodeTotal(bytes) {
            val tlv = readAll(LIMITS)
            val noise = tlv[NOISE_STATIC_KEY] ?: malformed("missing noise static key")
            val signing = tlv[SIGNING_KEY] ?: malformed("missing signing key")
            val seq = tlv[ANNOUNCE_SEQ]?.exactly(4, "announce seq")?.let { b ->
                b.fold(0L) { acc, byte -> (acc shl 8) or (byte.toLong() and 0xFF) }
            }
            Announce(
                nickname = tlv[NICKNAME]?.let { utf8(it, "nickname") },
                noiseStaticKey = noise.exactly(KEY_SIZE, "noise static key"),
                signingKey = signing.exactly(KEY_SIZE, "signing key"),
                announceSeq = seq,
            )
        }
    }
}
