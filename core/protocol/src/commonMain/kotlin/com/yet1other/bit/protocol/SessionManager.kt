package com.yet1other.bit.protocol

import com.yet1other.bit.common.Log
import com.yet1other.bit.common.state.MonotonicClock
import com.yet1other.bit.common.state.Timers
import com.yet1other.bit.crypto.HandshakeResult
import com.yet1other.bit.crypto.HandshakeStep
import com.yet1other.bit.crypto.IdentityProof
import com.yet1other.bit.crypto.KeyPair
import com.yet1other.bit.crypto.NoiseRole
import com.yet1other.bit.crypto.NoiseXxHandshake
import com.yet1other.bit.crypto.OpenResult
import com.yet1other.bit.crypto.TransportCipher
import com.yet1other.bit.crypto.X25519
import com.yet1other.bit.mesh.MeshRouter
import com.yet1other.bit.mesh.MeshSendResult
import com.yet1other.bit.mesh.ReceivedPacket
import com.yet1other.bit.mesh.wire.PacketType
import com.yet1other.bit.transport.LinkId
import com.yet1other.bit.transport.PeerId
import com.yet1other.bit.vault.IdentityKeys
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * One Noise XX session per peer (architecture §4.2, ADR-004, ADR-029), owned by one actor: every command —
 * a packet, a neighbor change, a timer, a send — runs on the coroutine that drains [commands], so the
 * handshake objects and ciphers are never shared. Sessions live in memory only.
 *
 * M2 (one hop): a session starts when a link to the peer is Ready; a new link resets it. The lower `PeerId`
 * initiates; the higher one initiates too after [FALLBACK_MS], or when it gets a transport message it cannot
 * open. Messages 2 and 3 prove the sender's `PeerId` (signing key + bind signature, ADR-029).
 */
class SessionManager(
    private val identity: IdentityKeys,
    private val mesh: MeshRouter,
    private val scope: CoroutineScope,
    private val clock: MonotonicClock,
    private val ephemerals: () -> KeyPair = X25519::generate,
    /** How long the higher PeerId waits for the lower one's message 1 before it initiates too. */
    private val fallbackMs: Long = FALLBACK_MS,
) : SessionLayer {

    private val self = PeerId.of(identity.peerId)
    private val commands = Channel<Command>(COMMAND_QUEUE)
    private val sessions = HashMap<PeerId, PeerSession>()
    private val timers = Timers<SessionTimer>(scope, clock) { commands.trySend(Command.TimerFired(it)) }
    private val receivedFlow = MutableSharedFlow<InboundPayload>(extraBufferCapacity = 256)
    private val peersFlow = MutableSharedFlow<EstablishedPeer>(extraBufferCapacity = 64)
    private val establishedFlow = MutableStateFlow<Set<PeerId>>(emptySet())
    private val countersFlow = MutableStateFlow(SessionCounters())

    override val received: Flow<InboundPayload> = receivedFlow.asSharedFlow()
    override val peers: Flow<EstablishedPeer> = peersFlow.asSharedFlow()
    override val established: StateFlow<Set<PeerId>> = establishedFlow.asStateFlow()
    override val counters: StateFlow<SessionCounters> = countersFlow.asStateFlow()

    init {
        scope.launch { for (command in commands) handle(command) }
        scope.launch {
            mesh.received.collect { packet ->
                if (packet.type == PacketType.NoiseHandshake || packet.type == PacketType.NoiseTransport) {
                    commands.send(Command.Packet(packet))
                }
            }
        }
        scope.launch { mesh.neighborLinks.collect { commands.send(Command.Neighbors(it)) } }
    }

    override suspend fun send(to: PeerId, inner: ByteArray): SessionSendResult {
        val reply = CompletableDeferred<SessionSendResult>()
        if (!commands.trySend(Command.Send(to, inner, reply)).isSuccess) return SessionSendResult.Backpressure
        return reply.await()
    }

    private class PeerSession(val peer: PeerId) {
        /** The Ready link this session belongs to (M2: one hop). */
        var link: LinkId? = null
        var generation = 0
        var handshake: NoiseXxHandshake? = null
        var transport: TransportCipher? = null
        var epoch = 0
        var establishedAtMs = 0L

        /** The cipher before the last (re)handshake, kept for packets already on the way (§4.2). */
        var previous: TransportCipher? = null
        var previousEpoch = 0
        var previousUntilMs = 0L
        var failures = 0

        /** Last restart on a transport message that did not open (ADR-030: at most once per 5 s). */
        var lastRestartMs = Long.MIN_VALUE / 2
    }

    private sealed interface Command {
        class Packet(val packet: ReceivedPacket) : Command
        class Neighbors(val links: Map<PeerId, LinkId>) : Command
        class Send(val to: PeerId, val inner: ByteArray, val reply: CompletableDeferred<SessionSendResult>) : Command
        class TimerFired(val timer: SessionTimer) : Command
    }

    private sealed interface SessionTimer {
        val peer: PeerId
        val generation: Int

        data class HandshakeTimeout(override val peer: PeerId, override val generation: Int) : SessionTimer
        data class Retry(override val peer: PeerId, override val generation: Int) : SessionTimer
        data class Fallback(override val peer: PeerId, override val generation: Int) : SessionTimer
    }

    private fun handle(command: Command) {
        when (command) {
            is Command.Neighbors -> neighbors(command.links)
            is Command.Packet -> when (command.packet.type) {
                PacketType.NoiseHandshake -> handshakePacket(command.packet)
                else -> transportPacket(command.packet)
            }
            is Command.Send -> command.reply.complete(seal(command.to, command.inner))
            is Command.TimerFired -> timer(command.timer)
        }
    }

    // --- links -------------------------------------------------------------------------------------------

    private fun neighbors(links: Map<PeerId, LinkId>) {
        for ((peer, link) in links) {
            val session = sessions.getOrPut(peer) { PeerSession(peer) }
            if (session.link == link) continue
            if (session.link != null) {
                // Still connected, on another link (a duplicate link was closed): keep the session.
                session.link = link
                continue
            }
            // The peer is back after having no Ready link (first contact, a drop, a restart): start over (ADR-029).
            reset(session)
            session.link = link
            if (self < peer) {
                initiate(session)
            } else {
                timers.start(SessionTimer.Fallback(peer, session.generation), clock.nowMs() + fallbackMs)
            }
        }
        for (session in sessions.values) {
            if (session.link != null && session.peer !in links) {
                reset(session)
                session.link = null
            }
        }
        publishEstablished()
    }

    private fun reset(session: PeerSession) {
        session.generation++
        session.handshake = null
        session.transport = null
        session.previous = null
        session.failures = 0
    }

    // --- handshake ---------------------------------------------------------------------------------------

    private fun initiate(session: PeerSession) {
        val handshake = NoiseXxHandshake(NoiseRole.Initiator, identity.noiseStatic, PROLOGUE)
        val step = handshake.writeMessage(ephemerals()) { ByteArray(0) }
        if (step !is HandshakeStep.Write) return failHandshake(session)
        session.handshake = handshake
        countersFlow.update { it.copy(handshakesStarted = it.handshakesStarted + 1) }
        sendHandshake(session.peer, STAGE_1, step.message)
        timers.start(SessionTimer.HandshakeTimeout(session.peer, session.generation), clock.nowMs() + HANDSHAKE_TIMEOUT_MS)
    }

    private fun handshakePacket(packet: ReceivedPacket) {
        val bytes = packet.payload
        if (bytes.isEmpty()) return countBad()
        val session = sessions.getOrPut(packet.sender) { PeerSession(packet.sender) }
        val message = bytes.copyOfRange(1, bytes.size)
        when (bytes[0].toInt()) {
            STAGE_1 -> {
                val mine = session.handshake
                if (mine != null && mine.canRead(NoiseRole.Initiator) && packet.sender > self) {
                    return // both initiated; the lower PeerId (mine) stays initiator, they yield (§4.2)
                }
                respond(session, message)
            }
            STAGE_2 -> {
                val handshake = session.handshake?.takeIf { it.canRead(NoiseRole.Initiator) } ?: return countBad()
                val read = handshake.readMessage(message) as? HandshakeStep.Read ?: return failHandshake(session)
                val remote = handshake.remoteStaticKey ?: return failHandshake(session)
                val proven = prove(packet.sender, remote, read) ?: return failHandshake(session, identity = true)
                val written = handshake.writeMessage(ephemerals()) { h -> myPayload(h) }
                if (written !is HandshakeStep.Write) return failHandshake(session)
                sendHandshake(session.peer, STAGE_3, written.message)
                establish(session, written.result ?: return failHandshake(session), proven)
            }
            STAGE_3 -> {
                val handshake = session.handshake?.takeIf { it.canRead(NoiseRole.Responder) } ?: return countBad()
                val read = handshake.readMessage(message) as? HandshakeStep.Read ?: return failHandshake(session)
                val result = read.result ?: return failHandshake(session)
                val proven = prove(packet.sender, result.remoteStatic, read) ?: return failHandshake(session, identity = true)
                establish(session, result, proven)
            }
            else -> countBad()
        }
    }

    private fun respond(session: PeerSession, message1: ByteArray) {
        val handshake = NoiseXxHandshake(NoiseRole.Responder, identity.noiseStatic, PROLOGUE)
        if (handshake.readMessage(message1) !is HandshakeStep.Read) return failHandshake(session)
        val written = handshake.writeMessage(ephemerals()) { h -> myPayload(h) }
        if (written !is HandshakeStep.Write) return failHandshake(session)
        timers.cancel(SessionTimer.Fallback(session.peer, session.generation))
        session.handshake = handshake
        sendHandshake(session.peer, STAGE_2, written.message)
        timers.start(SessionTimer.HandshakeTimeout(session.peer, session.generation), clock.nowMs() + HANDSHAKE_TIMEOUT_MS)
    }

    private fun myPayload(handshakeHash: ByteArray): ByteArray = HandshakePayload(
        protocolVersion = PROTOCOL_VERSION,
        signingKey = identity.signing.publicKey,
        bindSignature = IdentityProof.sign(identity.signing.privateKey, handshakeHash),
    ).encode()

    private fun prove(sender: PeerId, remoteStatic: ByteArray, read: HandshakeStep.Read): EstablishedPeer? =
        IdentityBinding.prove(sender, remoteStatic, read.payload, read.hashBeforePayload)

    private fun establish(session: PeerSession, result: HandshakeResult, peer: EstablishedPeer) {
        timers.cancel(SessionTimer.HandshakeTimeout(session.peer, session.generation))
        timers.cancel(SessionTimer.Fallback(session.peer, session.generation))
        session.transport?.let {
            session.previous = it
            session.previousEpoch = session.epoch
            session.previousUntilMs = clock.nowMs() + PREVIOUS_KEYS_MS
        }
        session.transport = TransportCipher(result.keys)
        session.epoch = epochOf(result.handshakeHash)
        session.handshake = null
        session.establishedAtMs = clock.nowMs()
        session.failures = 0
        countersFlow.update { it.copy(handshakesCompleted = it.handshakesCompleted + 1) }
        peersFlow.tryEmit(EstablishedPeer(peer.peer, peer.fingerprint, peer.noiseKey, peer.signingKey, session.epoch))
        publishEstablished()
    }

    private fun failHandshake(session: PeerSession, identity: Boolean = false) {
        timers.cancel(SessionTimer.HandshakeTimeout(session.peer, session.generation))
        session.handshake = null
        session.failures++
        countersFlow.update {
            it.copy(
                handshakeFailures = it.handshakeFailures + 1,
                identityBindFailures = it.identityBindFailures + if (identity) 1 else 0,
            )
        }
        if (identity) Log.w(TAG, "handshake failed: identity not proven")
        if (session.link != null && session.transport == null) {
            timers.start(SessionTimer.Retry(session.peer, session.generation), clock.nowMs() + retryMs(session.failures))
        }
    }

    private fun sendHandshake(to: PeerId, stage: Int, message: ByteArray) {
        mesh.sendDirected(to, PacketType.NoiseHandshake, byteArrayOf(stage.toByte()) + message)
    }

    // --- transport ---------------------------------------------------------------------------------------

    private fun seal(to: PeerId, inner: ByteArray): SessionSendResult {
        val session = sessions[to]
        val cipher = session?.transport ?: return SessionSendResult.NoSession
        if (session.handshake == null && rekeyDue(session, cipher)) initiate(session)
        val (plaintext, padded) = TransportPadding.pad(inner)
        val sealed = cipher.seal(plaintext)
        return when (val result = mesh.sendDirected(to, PacketType.NoiseTransport, sealed, padded)) {
            is MeshSendResult.Sent -> SessionSendResult.Sent(result.packetIds.map { it.value }, result.link, session.epoch)
            MeshSendResult.NoRoute -> SessionSendResult.NoRoute
            MeshSendResult.Backpressure -> SessionSendResult.Backpressure
        }
    }

    private fun rekeyDue(session: PeerSession, cipher: TransportCipher): Boolean =
        cipher.sealed >= REKEY_MESSAGES || clock.nowMs() - session.establishedAtMs >= REKEY_AFTER_MS

    private fun transportPacket(packet: ReceivedPacket) {
        val session = sessions.getOrPut(packet.sender) { PeerSession(packet.sender) }
        val opened = open(session, packet.payload)
        if (opened == null) {
            if (restartAllowed(session, packet)) {
                // Message 3 was lost (the initiator is done once it wrote it): start over now, not after 20 s.
                timers.cancel(SessionTimer.HandshakeTimeout(session.peer, session.generation))
                session.handshake = null
                session.lastRestartMs = clock.nowMs()
                initiate(session)
            }
            return
        }
        val inner = TransportPadding.unpad(opened.second) ?: return countBad()
        // ADR-028: the hop ack goes only now that the packet opened, with the epoch of the session that opened it.
        mesh.ackOpened(packet, opened.first)
        receivedFlow.tryEmit(InboundPayload(packet.sender, packet.hops, packet.ingress, inner))
    }

    /**
     * ADR-030: a message that does not open changes nothing, except here: (a) we are a responder still waiting
     * for message 3, (b) the packet came straight from that peer on the link the session uses, (c) no such
     * restart in the last 5 s. A relayed packet never restarts anything.
     */
    private fun restartAllowed(session: PeerSession, packet: ReceivedPacket): Boolean {
        val pending = session.handshake ?: return false
        val waitingForMessage3 = pending.role == NoiseRole.Responder && !pending.canWrite
        val direct = packet.hops == 0 && session.link != null && packet.ingress == session.link
        val rested = clock.nowMs() - session.lastRestartMs >= RESTART_INTERVAL_MS
        return waitingForMessage3 && direct && rested
    }

    /** (epoch of the session that opened it, plaintext), or null. */
    private fun open(session: PeerSession, payload: ByteArray): Pair<Int, ByteArray>? {
        val ciphers = listOfNotNull(
            session.transport?.let { it to session.epoch },
            session.previous?.takeIf { clock.nowMs() < session.previousUntilMs }?.let { it to session.previousEpoch },
        )
        for ((cipher, epoch) in ciphers) {
            when (val result = cipher.open(payload)) {
                is OpenResult.Ok -> return epoch to result.plaintext
                OpenResult.Replay -> {
                    countersFlow.update { it.copy(replays = it.replays + 1) }
                    return null
                }
                OpenResult.Invalid -> Unit
            }
        }
        countersFlow.update { it.copy(openFailures = it.openFailures + 1) }
        return null
    }

    // --- timers ------------------------------------------------------------------------------------------

    private fun timer(timer: SessionTimer) {
        val session = sessions[timer.peer]?.takeIf { it.generation == timer.generation } ?: return
        when (timer) {
            is SessionTimer.HandshakeTimeout -> if (session.handshake != null) failHandshake(session)
            is SessionTimer.Retry, is SessionTimer.Fallback ->
                if (session.link != null && session.handshake == null && session.transport == null) initiate(session)
        }
    }

    /** First 4 bytes of the handshake hash, never 0 (0 = a relay's custody ack). */
    private fun epochOf(handshakeHash: ByteArray): Int {
        var value = 0
        for (i in 0 until 4) value = (value shl 8) or (handshakeHash[i].toInt() and 0xFF)
        return if (value == 0) 1 else value
    }

    private fun publishEstablished() {
        establishedFlow.value = sessions.values.filter { it.transport != null }.map { it.peer }.toSet()
    }

    private fun countBad() {
        countersFlow.update { it.copy(openFailures = it.openFailures + 1) }
    }

    /** True when this handshake was started in [role] and waits for the other side's next message. */
    private fun NoiseXxHandshake.canRead(role: NoiseRole): Boolean = this.role == role && !canWrite

    companion object {
        private const val TAG = "Sessions"
        const val PROTOCOL_VERSION = 1

        /** ADR-004: `"bitmessage/noise/1"` + protocol version. */
        val PROLOGUE: ByteArray = "bitmessage/noise/1".encodeToByteArray() + byteArrayOf(PROTOCOL_VERSION.toByte())

        private const val STAGE_1 = 1
        private const val STAGE_2 = 2
        private const val STAGE_3 = 3
        private const val COMMAND_QUEUE = 1_024

        /** §4.2 */
        const val HANDSHAKE_TIMEOUT_MS = 20_000L
        const val FALLBACK_MS = 5_000L
        const val RESTART_INTERVAL_MS = 5_000L
        const val PREVIOUS_KEYS_MS = 60_000L
        const val REKEY_MESSAGES = 1L shl 20
        const val REKEY_AFTER_MS = 24 * 60 * 60_000L

        /** Failed → None after 5, 15, 60 s. */
        fun retryMs(failures: Int): Long = when (failures) {
            0, 1 -> 5_000L
            2 -> 15_000L
            else -> 60_000L
        }
    }
}
