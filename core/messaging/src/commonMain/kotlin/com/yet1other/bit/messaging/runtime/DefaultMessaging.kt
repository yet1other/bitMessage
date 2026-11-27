package com.yet1other.bit.messaging.runtime

import com.yet1other.bit.common.Log
import com.yet1other.bit.common.state.MonotonicClock
import com.yet1other.bit.common.state.RandomBytes
import com.yet1other.bit.common.state.WallClock
import com.yet1other.bit.database.chat.ChatDao
import com.yet1other.bit.database.identity.IdentityDao
import com.yet1other.bit.database.message.MessageDao
import com.yet1other.bit.database.message.MessageStatus
import com.yet1other.bit.database.message.NewOutgoing
import com.yet1other.bit.mesh.MeshCounters
import com.yet1other.bit.mesh.MeshRouter
import com.yet1other.bit.mesh.MeshRouterFactory
import com.yet1other.bit.messaging.MeshRuntime
import com.yet1other.bit.messaging.MessageId
import com.yet1other.bit.domain.chat.MessageText
import com.yet1other.bit.messaging.Messaging
import com.yet1other.bit.messaging.RuntimeMode
import com.yet1other.bit.messaging.SendTextResult
import com.yet1other.bit.messaging.delivery.DeliveryEngine
import com.yet1other.bit.messaging.delivery.DeliveryEvent
import com.yet1other.bit.messaging.delivery.RestoredEntry
import com.yet1other.bit.messaging.inbox.Inbox
import com.yet1other.bit.messaging.inbox.InboxCounters
import com.yet1other.bit.messaging.session.SessionLayer
import com.yet1other.bit.messaging.session.SessionLayerFactory
import com.yet1other.bit.transport.LinkManager
import com.yet1other.bit.transport.LinkManagerFactory
import com.yet1other.bit.transport.PeerId
import com.yet1other.bit.vault.KeyVault
import com.yet1other.bit.vault.KeyVaultResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** A snapshot of the M1 counters for logs and the device tests (no identifiers, architecture §9.2). */
data class Diagnostics(
    val mesh: MeshCounters = MeshCounters(),
    val inbox: InboxCounters = InboxCounters(),
    val linkUnexpectedEvents: Long = 0,
    val deliveryUnexpectedEvents: Long = 0,
    val openDeliveries: Int = 0,
)

/**
 * The M1 runtime: opens the vault (creating the identity once, ADR-005), then builds the stack of one run —
 * link manager, mesh router, session layer, delivery engine, inbox — each owner on its own single-threaded
 * dispatcher (architecture §7.1). A peer with a Ready link gets its private chat (ADR-027).
 */
class DefaultMessaging(
    private val vault: KeyVault,
    private val identities: IdentityDao,
    private val chats: ChatDao,
    private val messages: MessageDao,
    private val linkManagers: LinkManagerFactory,
    private val routers: MeshRouterFactory,
    private val sessions: SessionLayerFactory,
    private val clock: MonotonicClock,
    private val wall: WallClock,
    private val random: RandomBytes,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val ownerDispatcher: () -> CoroutineDispatcher = { Dispatchers.Default.limitedParallelism(1) },
) : Messaging, MeshRuntime {

    private class Stack(
        val self: PeerId,
        val links: LinkManager,
        val mesh: MeshRouter,
        val session: SessionLayer,
        val delivery: DeliveryEngine,
        val inbox: Inbox,
    )

    private val mutableMode = MutableStateFlow(RuntimeMode.Stopped)
    private val mutableNearby = MutableStateFlow<Set<PeerId>>(emptySet())
    @kotlin.concurrent.Volatile private var stack: Stack? = null

    override val mode: StateFlow<RuntimeMode> = mutableMode.asStateFlow()
    override val nearby: StateFlow<Set<PeerId>> = mutableNearby.asStateFlow()

    /** The local PeerId once the runtime runs (debug tools only). */
    val self: PeerId? get() = stack?.self

    fun diagnostics(): Diagnostics {
        val s = stack ?: return Diagnostics()
        return Diagnostics(
            mesh = s.mesh.counters.value,
            inbox = s.inbox.counters.value,
            linkUnexpectedEvents = s.links.state.value.unexpectedEvents,
            deliveryUnexpectedEvents = s.delivery.state.value.unexpectedEvents,
            openDeliveries = s.delivery.state.value.entries.size,
        )
    }

    override fun start() {
        if (!mutableMode.compareAndSet(RuntimeMode.Stopped, RuntimeMode.Starting)) return
        scope.launch {
            val self = openIdentity() ?: return@launch
            build(self)
            mutableMode.value = RuntimeMode.Foreground
        }
    }

    private suspend fun openIdentity(): PeerId? {
        val keys = when (val result = vault.identity()) {
            is KeyVaultResult.Present -> result.value
            KeyVaultResult.Absent -> {
                if (identities.exists()) {
                    // The database knows an identity the vault lost: never create a new one silently (ADR-005).
                    fail("identity row without keys")
                    return null
                }
                when (val created = vault.createIdentity()) {
                    is KeyVaultResult.Present -> created.value
                    else -> {
                        fail("identity not created")
                        return null
                    }
                }
            }
            KeyVaultResult.Unavailable -> {
                mutableMode.value = RuntimeMode.Locked
                return null
            }
            is KeyVaultResult.Failed -> {
                fail(result.cause)
                return null
            }
        }
        identities.create(wall.nowEpochMs())
        return PeerId.of(keys.peerId)
    }

    private suspend fun build(self: PeerId) {
        val links = linkManagers.create(self, CoroutineScope(scope.coroutineContext + ownerDispatcher()))
        val mesh = routers.create(self, links, CoroutineScope(scope.coroutineContext + ownerDispatcher()))
        val session = sessions.create(mesh)
        val deliveryScope = CoroutineScope(scope.coroutineContext + ownerDispatcher())
        val delivery = DeliveryEngine(deliveryScope, session, messages, clock, wall)
        val inbox = Inbox(CoroutineScope(scope.coroutineContext + ownerDispatcher()), session, chats, messages, wall, delivery::offer)
        // Visible before the Outbox is read: a message sent from now on is offered to the engine directly;
        // one that is also in the snapshot is skipped by the reducer.
        stack = Stack(self, links, mesh, session, delivery, inbox)

        val open = messages.openOutbox().map { row ->
            RestoredEntry(MessageId.of(row.message_id), PeerId.of(row.recipient), inFlight = row.state == "IN_FLIGHT")
        }
        delivery.offer(DeliveryEvent.Restored(open))

        scope.launch {
            var before = emptySet<PeerId>()
            mesh.neighbors.collect { now ->
                for (peer in now - before) {
                    chats.ensurePrivateChat(peer.toBytes(), wall.nowEpochMs())
                    inbox.peerReachable(peer)
                }
                before = now
                mutableNearby.value = now
                delivery.offer(DeliveryEvent.Reachable(now))
            }
        }
        if (!session.available) Log.i(TAG, "no session layer in this build: messages stay queued")
        links.start()
    }

    override suspend fun sendText(chatId: Long, text: String): SendTextResult {
        val body = MessageText.normalize(text) ?: return SendTextResult.Invalid
        val peerBytes = chats.peerOf(chatId) ?: return SendTextResult.NoSuchChat
        val peer = PeerId.of(peerBytes)
        val id = MessageId.of(random.next(MessageId.SIZE))
        val now = wall.nowEpochMs()
        val running = stack
        val path = running != null && running.session.available && peer in mutableNearby.value
        messages.insertOutgoing(
            NewOutgoing(
                messageId = id.toBytes(),
                chatId = chatId,
                recipient = peerBytes,
                body = body,
                nowMs = now,
                expiresAtMs = now + OUTBOX_PERIOD_MS,
                status = if (path) MessageStatus.SENDING else MessageStatus.QUEUED,
            ),
        )
        running?.delivery?.offer(DeliveryEvent.Enqueued(id, peer))
        return SendTextResult.Committed(id)
    }

    override suspend fun chatWith(peer: PeerId): Long = chats.ensurePrivateChat(peer.toBytes(), wall.nowEpochMs())

    private fun fail(reason: String) {
        Log.e(TAG, "runtime failed: $reason")
        mutableMode.value = RuntimeMode.Failed
    }

    private companion object {
        const val TAG = "Runtime"

        /** ADR-025 default (72 h). Not enforced before M4. */
        const val OUTBOX_PERIOD_MS = 72 * 60 * 60_000L
    }
}
