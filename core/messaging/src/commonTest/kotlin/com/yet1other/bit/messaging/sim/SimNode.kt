package com.yet1other.bit.messaging.sim

import app.cash.sqldelight.async.coroutines.awaitAsList
import com.yet1other.bit.common.AppDispatchers
import com.yet1other.bit.common.state.MonotonicClock
import com.yet1other.bit.common.state.RandomBytes
import com.yet1other.bit.common.state.WallClock
import com.yet1other.bit.database.AppDatabase
import com.yet1other.bit.database.di.DatabaseDaos
import com.yet1other.bit.database.driver.DriverResult
import com.yet1other.bit.mesh.DefaultMeshRouter
import com.yet1other.bit.mesh.MeshRouter
import com.yet1other.bit.mesh.MeshRouterFactory
import com.yet1other.bit.mesh.MeshSendResult
import com.yet1other.bit.mesh.wire.PacketType
import com.yet1other.bit.messaging.RuntimeMode
import com.yet1other.bit.messaging.SendTextResult
import com.yet1other.bit.messaging.runtime.DefaultMessaging
import com.yet1other.bit.messaging.session.InboundPayload
import com.yet1other.bit.messaging.session.SessionLayer
import com.yet1other.bit.messaging.session.SessionLayerFactory
import com.yet1other.bit.messaging.session.SessionSendResult
import com.yet1other.bit.testing.FakeRadio
import com.yet1other.bit.testing.MemorySecretStore
import com.yet1other.bit.testing.SimAir
import com.yet1other.bit.testing.inMemoryDatabaseDriverFactory
import com.yet1other.bit.transport.LinkManagerFactory
import com.yet1other.bit.transport.PeerId
import com.yet1other.bit.transport.link.DefaultLinkManager
import com.yet1other.bit.vault.DefaultKeyVault
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlin.random.Random
import kotlin.test.fail

/** The raw-mode session of ADR-027 for tests: inner payloads in plaintext, packet type 0x1F. */
private class PlaintextSessionLayer(private val mesh: MeshRouter) : SessionLayer {
    override val available = true
    override fun send(to: PeerId, inner: ByteArray): SessionSendResult = when (val r = mesh.sendDirected(to, RAW, inner)) {
        is MeshSendResult.Sent -> SessionSendResult.Sent(r.packetId.value)
        MeshSendResult.NoRoute -> SessionSendResult.NoRoute
        MeshSendResult.Backpressure -> SessionSendResult.Backpressure
    }
    override val received: Flow<InboundPayload> =
        mesh.received.filter { it.type == RAW }.map { InboundPayload(it.sender, it.hops, it.ingress, it.payload) }

    companion object {
        val RAW = PacketType(0x1F)
    }
}

/**
 * One simulated phone: the real stack (link manager … inbox) over a [FakeRadio], an in-memory SQLite
 * database and an in-memory vault. [kill] drops memory and links; [start] after it is an app restart that
 * keeps the database and the vault, as a process kill does (architecture §10.1).
 */
class SimNode(val name: String, private val air: SimAir, private val test: TestScope, seed: Long) {
    private val dispatcher = StandardTestDispatcher(test.testScheduler)
    private val store = MemorySecretStore()
    private val database = AppDatabase((inMemoryDatabaseDriverFactory().create(null) as DriverResult.Ok).driver)
    private val daos = DatabaseDaos.create(database, AppDispatchers(default = dispatcher, io = dispatcher, unconfined = dispatcher))
    private val random = Random(seed)
    private val bytes = RandomBytes { random.nextBytes(it) }
    private val clock = MonotonicClock { test.testScheduler.currentTime }
    private val wall = WallClock { 1_800_000_000_000L + test.testScheduler.currentTime }

    private var job: Job? = null
    lateinit var runtime: DefaultMessaging
        private set
    lateinit var radio: FakeRadio
        private set

    val self: PeerId get() = runtime.self ?: fail("$name has not started")

    fun start() {
        val nodeJob = Job(test.backgroundScope.coroutineContext[Job])
        job = nodeJob
        val scope = CoroutineScope(test.backgroundScope.coroutineContext + dispatcher + nodeJob)
        radio = air.radio(name)
        val radioNow = radio
        runtime = DefaultMessaging(
            vault = DefaultKeyVault(store, bytes),
            identities = daos.identities,
            chats = daos.chats,
            messages = daos.messages,
            linkManagers = LinkManagerFactory { self, s -> DefaultLinkManager(self, radioNow, s, clock, bytes) },
            routers = MeshRouterFactory { self, links, s -> DefaultMeshRouter(self, links, s, clock, wall, bytes) },
            sessions = SessionLayerFactory { PlaintextSessionLayer(it) },
            clock = clock,
            wall = wall,
            random = bytes,
            scope = scope,
            ownerDispatcher = { dispatcher },
        )
        runtime.start()
        test.runCurrent()
        check(runtime.mode.value == RuntimeMode.Foreground) { "$name: ${runtime.mode.value}" }
    }

    /** The process dies: memory, timers and links are gone; the database and the vault stay. */
    fun kill() {
        job?.cancel()
        air.crash(name)
    }

    suspend fun chatWith(other: SimNode): Long = daos.chats.ensurePrivateChat(other.self.toBytes(), 0)

    suspend fun send(chat: Long, text: String) {
        check(runtime.sendText(chat, text) is SendTextResult.Committed)
    }

    /** Bodies of the messages this phone received, in display order. */
    suspend fun received(): List<String> =
        database.messageQueries.allMessages().awaitAsList().filter { it.status == "RECEIVED" }.map { it.body }

    /** Own messages by body → status. */
    suspend fun sentStatus(): Map<String, String> =
        database.messageQueries.allMessages().awaitAsList().filter { it.status != "RECEIVED" }.associate { it.body to it.status }
}

/** Advances virtual time in steps until [done] holds; fails with [what] after [maxMs]. */
suspend fun TestScope.awaitUntil(what: String, maxMs: Long = 30 * 60_000L, stepMs: Long = 500, done: suspend () -> Boolean) {
    var waited = 0L
    while (!done()) {
        if (waited >= maxMs) fail("timed out after ${maxMs / 1000} s (virtual): $what")
        advanceTimeBy(stepMs)
        runCurrent()
        waited += stepMs
    }
}
