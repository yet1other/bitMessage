package com.yet1other.bit.messaging.session

import com.yet1other.bit.mesh.MeshRouter
import com.yet1other.bit.transport.LinkId
import com.yet1other.bit.transport.PeerId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/**
 * What protects and carries inner payloads end to end. M2: `SessionManager` (Noise XX, `:core:protocol`).
 * M1: raw mode in debug builds (`:core:rawmode`, ADR-027), and nothing in release builds ([Unavailable]).
 * The app picks the implementation; `:core:messaging` never names the raw one.
 */
interface SessionLayer {
    /** False when this build has no way to send (a release build of M1). */
    val available: Boolean

    fun send(to: PeerId, inner: ByteArray): SessionSendResult

    val received: Flow<InboundPayload>
}

class InboundPayload(val from: PeerId, val hops: Int, val ingress: LinkId, val inner: ByteArray)

sealed interface SessionSendResult {
    /** Queued on a link; [packetId] of the (first) packet, for the Outbox row. */
    data class Sent(val packetId: Long) : SessionSendResult
    data object NoRoute : SessionSendResult
    data object Backpressure : SessionSendResult
    data object Unavailable : SessionSendResult
}

/** Builds the session layer of one runtime run on top of its router. Provided by the platform app. */
fun interface SessionLayerFactory {
    fun create(mesh: MeshRouter): SessionLayer

    companion object {
        /** The release build of M1: no Noise yet, no raw mode. Messages stay Queued. */
        val Unavailable = SessionLayerFactory { UnavailableSessionLayer }
    }
}

private object UnavailableSessionLayer : SessionLayer {
    override val available = false
    override fun send(to: PeerId, inner: ByteArray) = SessionSendResult.Unavailable
    override val received: Flow<InboundPayload> = emptyFlow()
}
