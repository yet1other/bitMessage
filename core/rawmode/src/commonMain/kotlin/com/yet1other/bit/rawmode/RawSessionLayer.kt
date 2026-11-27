package com.yet1other.bit.rawmode

import com.yet1other.bit.mesh.MeshRouter
import com.yet1other.bit.mesh.MeshSendResult
import com.yet1other.bit.mesh.wire.PacketType
import com.yet1other.bit.messaging.session.InboundPayload
import com.yet1other.bit.messaging.session.SessionLayer
import com.yet1other.bit.messaging.session.SessionLayerFactory
import com.yet1other.bit.messaging.session.SessionSendResult
import com.yet1other.bit.transport.PeerId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map

/**
 * Raw mode (ADR-027): the inner payload (code byte + TLV) travels in plaintext in a directed, unsigned
 * packet of type 0x1F. Anyone in range can read and forge it. Debug builds only; M2 replaces it with Noise.
 */
class RawSessionLayer(private val mesh: MeshRouter) : SessionLayer {
    override val available = true

    override fun send(to: PeerId, inner: ByteArray): SessionSendResult = when (val result = mesh.sendDirected(to, RAW, inner)) {
        is MeshSendResult.Sent -> SessionSendResult.Sent(result.packetId.value)
        MeshSendResult.NoRoute -> SessionSendResult.NoRoute
        MeshSendResult.Backpressure -> SessionSendResult.Backpressure
    }

    override val received: Flow<InboundPayload> = mesh.received
        .filter { it.type == RAW }
        .map { InboundPayload(it.sender, it.hops, it.ingress, it.payload) }

    companion object {
        /** Debug-only packet type (ADR-027). */
        val RAW = PacketType(0x1F)

        val factory = SessionLayerFactory { RawSessionLayer(it) }
    }
}
