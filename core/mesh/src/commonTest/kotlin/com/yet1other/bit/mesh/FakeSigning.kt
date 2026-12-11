package com.yet1other.bit.mesh

import com.yet1other.bit.common.bytes.readLongAt
import com.yet1other.bit.mesh.wire.PacketCodec
import com.yet1other.bit.transport.PeerId

/**
 * Stand-ins for Ed25519 and the fingerprint (the protocol side implements the real ones). The "signature" is the
 * signing key followed by a 32-byte digest of the signed bytes, so a changed byte or another key fails [verify].
 * Not a security property, only a test double that is sensitive to every byte.
 */
object FakeCrypto : PacketVerifier {
    fun signature(signingKey: ByteArray, bytes: ByteArray): ByteArray = signingKey + digest(bytes)

    override fun verify(signingKey: ByteArray, signed: ByteArray, signature: ByteArray): Boolean =
        signature.contentEquals(signature(signingKey, signed))

    override fun peerIdOf(noiseStaticKey: ByteArray, signingKey: ByteArray): PeerId =
        PeerId(noiseStaticKey.readLongAt(0) xor signingKey.readLongAt(0))

    private fun digest(bytes: ByteArray): ByteArray = ByteArray(32) { i ->
        var h = 0x9E3779B9L * (i + 1)
        for (b in bytes) h = (h xor (b.toLong() and 0xFF)) * 0x100000001B3L
        (h ushr 24).toByte()
    }
}

/** One fake identity: its keys, its `PeerId` (from [FakeCrypto.peerIdOf]) and a signer. */
class FakeIdentity(seed: Int) : PacketSigner {
    val noiseStaticKey = ByteArray(32) { (seed * 7 + it).toByte() }
    val signingKey = ByteArray(32) { (seed * 13 + it * 3).toByte() }
    override val self: PeerId = FakeCrypto.peerIdOf(noiseStaticKey, signingKey)
    override fun sign(bytes: ByteArray): ByteArray {
        val label = PacketCodec.SIGNATURE_LABEL
        require(bytes.size >= label.size && bytes.copyOf(label.size).contentEquals(label)) { "ADR-032: packet label only" }
        return FakeCrypto.signature(signingKey, bytes)
    }
}
