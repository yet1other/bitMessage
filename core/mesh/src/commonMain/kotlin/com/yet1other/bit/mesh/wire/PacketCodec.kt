package com.yet1other.bit.mesh.wire

import com.yet1other.bit.common.bytes.Decoded
import com.yet1other.bit.common.bytes.bytes
import com.yet1other.bit.common.bytes.decodeTotal
import com.yet1other.bit.common.bytes.malformed
import com.yet1other.bit.common.bytes.s64
import com.yet1other.bit.common.bytes.u16
import com.yet1other.bit.common.bytes.u8
import com.yet1other.bit.transport.PeerId
import kotlinx.io.Buffer
import kotlinx.io.readByteArray

/** The mesh packet header of architecture §5.3, big-endian. Total: bad input is [Decoded.Malformed]. */
object PacketCodec {
    private const val FLAG_RECIPIENT = 0x01
    private const val FLAG_SIGNED = 0x02
    private const val FLAG_PADDED = 0x04
    private const val FLAG_FRAGMENT_OF_SIGNED = 0x08
    private const val FLAGS_RESERVED = 0xF0

    fun encode(packet: MeshPacket): ByteArray {
        require(packet.encodedSize <= MeshPacket.MAX_SIZE) { "packet over ${MeshPacket.MAX_SIZE} B: fragment it" }
        var flags = 0
        if (packet.recipient != null) flags = flags or FLAG_RECIPIENT
        if (packet.signature != null) flags = flags or FLAG_SIGNED
        if (packet.padded) flags = flags or FLAG_PADDED
        if (packet.fragmentOfSigned) flags = flags or FLAG_FRAGMENT_OF_SIGNED
        return Buffer().apply {
            writeByte(MeshPacket.VERSION.toByte())
            writeByte(packet.type.code.toByte())
            writeByte(((packet.initialTtl shl 4) or packet.hops).toByte())
            writeByte(flags.toByte())
            writeLong(packet.timestampMs)
            writeLong(packet.packetId.value)
            writeLong(packet.sender.value)
            packet.recipient?.let { writeLong(it.value) }
            writeShort(packet.payload.size.toShort())
            write(packet.payload)
            packet.signature?.let { write(it) }
        }.readByteArray()
    }

    /** [Decoded.Malformed] with reason "version" for another major version (counted as `version_drops`). */
    fun decode(bytes: ByteArray): Decoded<MeshPacket> {
        if (bytes.size > MeshPacket.MAX_SIZE) return Decoded.Malformed("over max size")
        return decodeTotal(bytes) {
            val version = u8("version")
            if (version != MeshPacket.VERSION) malformed(VERSION_MISMATCH)
            val type = PacketType(u8("type"))
            val ttl = u8("ttl")
            val initialTtl = ttl ushr 4
            val hops = ttl and 0x0F
            if (initialTtl !in 1..MeshPacket.MAX_TTL || hops > initialTtl) malformed("ttl")
            val flags = u8("flags")
            if (flags and FLAGS_RESERVED != 0) malformed("reserved flags")
            val timestamp = s64("timestamp")
            val packetId = PacketId(s64("packetId"))
            val sender = PeerId(s64("sender"))
            val recipient = if (flags and FLAG_RECIPIENT != 0) PeerId(s64("recipient")) else null
            val signed = flags and FLAG_SIGNED != 0
            val header = if (recipient != null) MeshPacket.DIRECTED_HEADER else MeshPacket.BROADCAST_HEADER
            val maxPayload = MeshPacket.MAX_SIZE - header - (if (signed) MeshPacket.SIGNATURE_SIZE else 0)
            val length = u16("payloadLength")
            if (length > maxPayload) malformed("payload length")
            val payload = bytes(length, "payload")
            val signature = if (signed) bytes(MeshPacket.SIGNATURE_SIZE, "signature") else null
            MeshPacket(
                type = type,
                initialTtl = initialTtl,
                hops = hops,
                padded = flags and FLAG_PADDED != 0,
                fragmentOfSigned = flags and FLAG_FRAGMENT_OF_SIGNED != 0,
                timestampMs = timestamp,
                packetId = packetId,
                sender = sender,
                recipient = recipient,
                payload = payload,
                signature = signature,
            )
        }
    }

    const val VERSION_MISMATCH = "version"
}
