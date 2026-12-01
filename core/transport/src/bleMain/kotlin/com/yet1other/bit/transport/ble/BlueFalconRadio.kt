package com.yet1other.bit.transport.ble

import com.yet1other.bit.common.Log
import com.yet1other.bit.transport.radio.BleRadio
import com.yet1other.bit.transport.radio.RadioDeviceRef
import com.yet1other.bit.transport.radio.RadioEvent
import com.yet1other.bit.transport.radio.WriteResult
import dev.bluefalcon.core.BlueFalconEngine
import dev.bluefalcon.core.BluetoothCharacteristic
import dev.bluefalcon.core.BluetoothManagerState
import dev.bluefalcon.core.BluetoothPeripheral
import dev.bluefalcon.core.BluetoothPeripheralState
import dev.bluefalcon.core.CharacteristicWriteKey
import dev.bluefalcon.core.CharacteristicWriteResult
import dev.bluefalcon.core.CharacteristicWriteType
import dev.bluefalcon.core.NotificationSubscriptionResult
import dev.bluefalcon.core.ScanConfig
import dev.bluefalcon.core.ServiceDiscoveryPhase
import dev.bluefalcon.core.ServiceDiscoveryUpdate
import dev.bluefalcon.core.ServiceFilter
import dev.bluefalcon.peripheral.AdvertiseConfig
import dev.bluefalcon.peripheral.AdvertiseMode
import dev.bluefalcon.peripheral.BlueFalconPeripheral
import dev.bluefalcon.peripheral.CharacteristicProperty
import dev.bluefalcon.peripheral.GattCharacteristicConfig
import dev.bluefalcon.peripheral.GattCharacteristicId
import dev.bluefalcon.peripheral.GattCharacteristicWriteBatchRequest
import dev.bluefalcon.peripheral.GattCharacteristicWriteRequest
import dev.bluefalcon.peripheral.GattDescriptorWriteRequest
import dev.bluefalcon.peripheral.GattResponseStatus
import dev.bluefalcon.peripheral.GattServerRequest
import dev.bluefalcon.peripheral.GattServiceConfig
import dev.bluefalcon.peripheral.NotificationResult
import dev.bluefalcon.peripheral.PeripheralConfig
import dev.bluefalcon.peripheral.PeripheralManagerState
import dev.bluefalcon.peripheral.PeripheralSession
import dev.bluefalcon.peripheral.SessionState
import dev.bluefalcon.core.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.concurrent.Volatile
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

/**
 * [BleRadio] over Blue Falcon (ADR-003): the engine for the central role, `BlueFalconPeripheral` for the
 * GATT server. One service, `rx` (write without response, centrals → us) and `tx` (notify, us → centrals),
 * architecture §5.2. Platform callbacks become [RadioEvent]s and nothing else; policy lives in the link manager.
 *
 * Logs carry reasons and sizes only, never a device identifier (architecture §9.2).
 */
class BlueFalconRadio(
    private val engine: BlueFalconEngine,
    private val peripheral: BlueFalconPeripheral,
    private val scope: CoroutineScope,
    /**
     * The engine discovers services by itself after connect (Blue Falcon's Android engine does, its Apple engine
     * does not). Then we wait for that discovery and never start a second one: a second discovery replaces the
     * characteristic objects under us (docs/drafts: the Blue Falcon issue).
     */
    private val engineDiscoversOnConnect: Boolean = false,
) : BleRadio {

    private val eventChannel = Channel<RadioEvent>(EVENT_BUFFER)
    override val events: Flow<RadioEvent> = eventChannel.consumeAsFlow()

    private val centrals = HashMap<String, CentralConnection>() // guarded by stateLock
    private val sessions = HashMap<String, ServerSession>() // guarded by stateLock
    private val stateLock = Mutex()
    private val peripheralLock = Mutex()
    private val lastSighting = HashMap<String, TimeSource.Monotonic.ValueTimeMark>() // scan collector only

    @Volatile private var scanJob: Job? = null
    @Volatile private var wantAdvertising = false

    private class CentralConnection(var peripheral: BluetoothPeripheral) {
        var ready = false
        var setup: Job? = null
    }

    private class ServerSession(val session: PeripheralSession) {
        var reportedReady = false
        var watch: Job? = null
    }

    init {
        scope.launch {
            var last: Boolean? = null
            engine.managerState.collect { state ->
                val on = state == BluetoothManagerState.Ready
                if (on != last) emit(RadioEvent.AdapterChanged(on))
                last = on
            }
        }
        // Sightings: each advertisement (RSSI update), and each device newly added to Blue Falcon's set. The set
        // keeps devices from earlier scans, an iPhone's old private address included, so re-emitted members are
        // not sightings (device run 2026-12-01: 10 s lost connecting to a stale address after Bluetooth on).
        scope.launch {
            var before = emptySet<String>()
            engine.peripherals.collect { set ->
                val now = set.map { it.uuid }.toSet()
                (now - before).forEach { sighted(it) }
                before = now
            }
        }
        scope.launch { engine.rssiUpdates.collect { (uuid, _) -> sighted(uuid) } }
        scope.launch {
            engine.connectionStateUpdates.collect { update ->
                if (update.state == BluetoothPeripheralState.Disconnected) centralGone(update.peripheral.uuid)
            }
        }
        scope.launch {
            engine.characteristicNotifications.collect { n ->
                if (n.characteristic.uuid == GattProfile.TX) {
                    val known = stateLock.withLock { centrals.containsKey(n.peripheral.uuid) }
                    if (known) emit(RadioEvent.SegmentReceived(RadioDeviceRef.Remote(n.peripheral.uuid), n.value))
                }
            }
        }
        scope.launch { peripheral.sessions.collect { onSessions(it) } }
        scope.launch { peripheral.requests.collect { onRequest(it) } }
        scope.launch {
            peripheral.state.collect { state ->
                if (state is PeripheralManagerState.Failed) {
                    Log.w(TAG, "GATT server failed: ${state.cause::class.simpleName}")
                }
            }
        }
    }

    // --- scanning and advertising -----------------------------------------------------------------

    /**
     * Scans for our service. Blue Falcon scans unfiltered at the Android platform level (it filters in
     * software, its issue #222), and Android moves an unfiltered scan to "opportunistic" after 30 minutes: it
     * then sees nothing unless another app scans (device run 2026-12-01: no reconnect for 400 s). So the scan
     * is restarted every [SCAN_REFRESH_MS]; one restart per 25 min is far from Android's 5 starts per 30 s.
     */
    override fun startScan() {
        // Always a fresh scan: after Bluetooth off and on the platform scan is gone even though our refresh
        // loop still waits (device run 2026-12-01: no reconnect after the adapter came back).
        scanJob?.cancel()
        scanJob = scope.launch {
            while (true) {
                runCatching {
                    engine.scan(listOf(ServiceFilter(GattProfile.SERVICE)), ScanConfig(allowDuplicates = true))
                }.onFailure { Log.w(TAG, "scan failed: ${it::class.simpleName}") }
                delay(SCAN_REFRESH_MS.milliseconds)
                runCatching { engine.stopScanning() }
                delay(SCAN_RESTART_GAP_MS.milliseconds)
            }
        }
    }

    override fun stopScan() {
        scanJob?.cancel()
        scanJob = null
        scope.launch { runCatching { engine.stopScanning() } }
    }

    override fun startAdvertising() {
        wantAdvertising = true
        scope.launch {
            peripheralLock.withLock {
                if (!wantAdvertising) return@withLock
                val state = peripheral.state.value
                if (state == PeripheralManagerState.Running || state == PeripheralManagerState.Starting) return@withLock
                if (state != PeripheralManagerState.Stopped) runCatching { peripheral.stop() }
                runCatching { peripheral.start(PeripheralConfig(advertiseConfig = advertiseConfig())) }
                    .onFailure { Log.w(TAG, "advertising failed: ${it::class.simpleName}") }
            }
        }
    }

    override fun stopAdvertising() {
        wantAdvertising = false
        scope.launch { peripheralLock.withLock { runCatching { peripheral.stop() } } }
    }

    private fun advertiseConfig() = AdvertiseConfig(
        serviceUuids = listOf(GattProfile.SERVICE.toString()),
        services = listOf(
            GattServiceConfig(
                uuid = GattProfile.SERVICE.toString(),
                characteristics = listOf(
                    GattCharacteristicConfig(
                        uuid = GattProfile.RX.toString(),
                        properties = setOf(CharacteristicProperty.WRITE_NO_RESPONSE, CharacteristicProperty.WRITE),
                    ),
                    GattCharacteristicConfig(
                        uuid = GattProfile.TX.toString(),
                        properties = setOf(CharacteristicProperty.NOTIFY),
                    ),
                ),
            ),
        ),
        advertiseMode = AdvertiseMode.LowLatency,
    )

    private suspend fun sighted(uuid: String) {
        val now = TimeSource.Monotonic.markNow()
        val last = lastSighting[uuid]
        if (last != null && last.elapsedNow().inWholeMilliseconds < SIGHTING_THROTTLE_MS) return
        lastSighting[uuid] = now
        emit(RadioEvent.Discovered(RadioDeviceRef.Remote(uuid)))
    }

    // --- central role ------------------------------------------------------------------------------

    override fun connect(ref: RadioDeviceRef.Remote) {
        scope.launch {
            val target = engine.peripherals.value.firstOrNull { it.uuid == ref.id } ?: engine.retrievePeripheral(ref.id)
            if (target == null) {
                emit(RadioEvent.GattFailed(ref, "unknown device"))
                return@launch
            }
            val connection = CentralConnection(target)
            stateLock.withLock { centrals[ref.id] = connection }
            connection.setup = scope.launch {
                try {
                    val maxSegment = setUpCentral(connection)
                    emit(RadioEvent.CentralReady(ref, maxSegment))
                } catch (e: Throwable) {
                    // A timeout is a failure; any other cancellation (the link went away) is not reported again.
                    if (e is CancellationException && e !is TimeoutCancellationException) throw e
                    Log.w(TAG, "central setup failed: ${e::class.simpleName}")
                    Log.d(TAG, "central setup failed: ${e.message}")
                    stateLock.withLock { centrals.remove(ref.id) }
                    runCatching { engine.disconnect(target) }
                    emit(RadioEvent.GattFailed(ref, e::class.simpleName ?: "setup"))
                }
            }
        }
    }

    /** All GATT work before the first frame (architecture §8.1): connect, services, MTU, CCCD. */
    private suspend fun setUpCentral(connection: CentralConnection): Int {
        val p = connection.peripheral
        withTimeout(CONNECT_TIMEOUT_MS.milliseconds) {
            awaitAfter(engine.connectionStateUpdates, trigger = { scope.launch { engine.connect(p, autoConnect = false) } }) {
                it.peripheral.uuid == p.uuid && it.state == BluetoothPeripheralState.Connected
            }
        }
        emit(RadioEvent.CentralConnected(RadioDeviceRef.Remote(p.uuid)))
        return withTimeout(SETUP_TIMEOUT_MS.milliseconds) {
            // Read services from the peripheral object the discovery event carries: the engine updates that one.
            var discovered: BluetoothPeripheral = p
            val ours: (ServiceDiscoveryUpdate) -> Boolean = {
                it.peripheral.uuid == p.uuid && it.phase == ServiceDiscoveryPhase.ServicesDiscovered &&
                    it.peripheral.services.any { s -> s.uuid == GattProfile.SERVICE }
            }
            if (engineDiscoversOnConnect && discovered.services.none { it.uuid == GattProfile.SERVICE }) {
                withTimeoutOrNull(AUTO_DISCOVERY_WAIT_MS.milliseconds) { engine.serviceDiscoveryUpdates.first(ours) }
                    ?.let { discovered = it.peripheral }
            }
            if (discovered.services.none { it.uuid == GattProfile.SERVICE }) {
                discovered = awaitAfter(engine.serviceDiscoveryUpdates, trigger = { engine.discoverServices(p, listOf(GattProfile.SERVICE)) }, predicate = ours).peripheral
            }
            var service = discovered.services.first { it.uuid == GattProfile.SERVICE }
            if (service.characteristics.none { it.uuid == GattProfile.TX } || service.characteristics.none { it.uuid == GattProfile.RX }) {
                service = awaitAfter(engine.serviceDiscoveryUpdates, trigger = {
                    engine.discoverCharacteristics(discovered, service, listOf(GattProfile.RX, GattProfile.TX))
                }) {
                    it.peripheral.uuid == p.uuid && it.phase == ServiceDiscoveryPhase.CharacteristicsDiscovered &&
                        it.service?.uuid == GattProfile.SERVICE
                }.service ?: discovered.services.first { it.uuid == GattProfile.SERVICE }
            }
            check(service.characteristics.any { it.uuid == GattProfile.RX } && service.characteristics.any { it.uuid == GattProfile.TX }) {
                "characteristics missing"
            }
            stateLock.withLock { connection.peripheral = discovered }

            // Android starts at 23 and needs a request; Apple negotiates on its own (the call is a query there).
            val key = CharacteristicWriteKey(p.uuid, CharacteristicWriteType.WithoutResponse)
            runCatching { engine.changeMTU(p, REQUESTED_MTU) }
            withTimeoutOrNull(MTU_WAIT_MS.milliseconds) {
                engine.characteristicWriteCapabilities.first { (it[key]?.maximumLength ?: 0) > DEFAULT_ATT_PAYLOAD }
            }

            subscribe(connection)
            stateLock.withLock { connection.ready = true }
            (engine.maximumWriteValueLength(p, CharacteristicWriteType.WithoutResponse) ?: DEFAULT_ATT_PAYLOAD)
                .coerceIn(DEFAULT_ATT_PAYLOAD, MAX_SEGMENT)
        }
    }

    /**
     * Enables notifications on TX. The characteristic is looked up at the moment of use: Android matches it by
     * native identity, and a rediscovery (the remote GATT database changed) replaces the native objects in place.
     * A stale or busy result is retried, the last time after a fresh service discovery.
     */
    private suspend fun subscribe(connection: CentralConnection) {
        var attempt = 0
        while (true) {
            val p = stateLock.withLock { connection.peripheral }
            val tx = current(p, GattProfile.TX) ?: error("tx missing")
            val failure = when (val sub = engine.setNotificationSubscription(p, tx, enabled = true)) {
                is NotificationSubscriptionResult.Updated -> if (sub.enabled) return else "notifications not enabled"
                is NotificationSubscriptionResult.Failed -> "subscription failed: ${sub.cause?.let { it::class.simpleName + " " + it.message }}"
                NotificationSubscriptionResult.Disconnected -> error("disconnected")
                NotificationSubscriptionResult.Unsupported -> error("subscription unsupported")
            }
            if (++attempt >= SUBSCRIBE_ATTEMPTS) error(failure)
            Log.d(TAG, "retrying the subscription: $failure")
            if (attempt == SUBSCRIBE_ATTEMPTS - 1) {
                val fresh = awaitAfter(engine.serviceDiscoveryUpdates, trigger = { engine.discoverServices(p, listOf(GattProfile.SERVICE)) }) {
                    it.peripheral.uuid == p.uuid && it.phase == ServiceDiscoveryPhase.ServicesDiscovered &&
                        it.peripheral.services.any { s -> s.uuid == GattProfile.SERVICE }
                }.peripheral
                stateLock.withLock { connection.peripheral = fresh }
            } else {
                delay(SUBSCRIBE_RETRY_MS.milliseconds)
            }
        }
    }

    private fun current(p: BluetoothPeripheral, uuid: Uuid): BluetoothCharacteristic? =
        p.services.firstOrNull { it.uuid == GattProfile.SERVICE }?.characteristics?.firstOrNull { it.uuid == uuid }

    private suspend fun centralGone(uuid: String) {
        val connection = stateLock.withLock { centrals.remove(uuid) } ?: return
        connection.setup?.cancel()
        emit(RadioEvent.Disconnected(RadioDeviceRef.Remote(uuid)))
    }

    // --- peripheral role ---------------------------------------------------------------------------

    private suspend fun onSessions(current: Set<PeripheralSession>) {
        val ids = current.map { it.id.value }.toSet()
        val added = current.filter { s -> stateLock.withLock { s.id.value !in sessions } }
        val removed = stateLock.withLock { sessions.keys.filter { it !in ids } }
        for (session in added) {
            val entry = ServerSession(session)
            stateLock.withLock { sessions[session.id.value] = entry }
            entry.watch = scope.launch {
                // iOS keeps the session of a central across its reconnects and has no disconnect callback for a
                // peripheral: the unsubscribe is the only sign the central is gone, and a new subscribe on the
                // same session is a new link (device run 2026-12-01: no LINK_HELLO after a reconnect).
                launch {
                    session.subscriptions.collect { subscribed ->
                        if (TX_ID in subscribed) reportReady(entry) else linkEnded(entry)
                    }
                }
                session.state.first { it == SessionState.Closed }
                serverSessionGone(session.id.value)
            }
        }
        removed.forEach { serverSessionGone(it) }
    }

    private suspend fun reportReady(entry: ServerSession) {
        val report = stateLock.withLock {
            !entry.reportedReady && true.also { entry.reportedReady = true }
        }
        if (!report) return
        val max = (entry.session.maximumUpdateValueLength.value ?: DEFAULT_ATT_PAYLOAD).coerceIn(DEFAULT_ATT_PAYLOAD, MAX_SEGMENT)
        emit(RadioEvent.PeripheralReady(RadioDeviceRef.Session(entry.session.id.value), max))
    }

    /** The central unsubscribed from TX: its link is over (the session may get a new one later). */
    private suspend fun linkEnded(entry: ServerSession) {
        val wasOpen = stateLock.withLock { entry.reportedReady.also { entry.reportedReady = false } }
        if (wasOpen) emit(RadioEvent.Disconnected(RadioDeviceRef.Session(entry.session.id.value)))
    }

    private suspend fun serverSessionGone(id: String) {
        val entry = stateLock.withLock { sessions.remove(id) } ?: return
        entry.watch?.cancel()
        linkEnded(entry)
    }

    private suspend fun onRequest(request: GattServerRequest) {
        when (request) {
            is GattCharacteristicWriteRequest -> {
                if (request.characteristicId.uuid == GattProfile.RX && !request.preparedWrite) {
                    deliver(request.session, request.value)
                    request.response?.respond(GattResponseStatus.Success)
                } else {
                    request.response?.respond(GattResponseStatus.WriteNotPermitted)
                }
            }
            is GattCharacteristicWriteBatchRequest -> {
                val writes = request.writes
                if (writes.all { it.characteristicId.uuid == GattProfile.RX && it.offset == 0 }) {
                    writes.forEach { deliver(request.session, it.value) }
                    request.response.respond(GattResponseStatus.Success)
                } else {
                    request.response.respond(GattResponseStatus.WriteNotPermitted)
                }
            }
            // The CCCD of `tx`: Android commits the subscription only after a Success answer.
            is GattDescriptorWriteRequest -> request.response?.respond(GattResponseStatus.Success)
            else -> request.response?.respond(GattResponseStatus.RequestNotSupported)
        }
    }

    /** A write may arrive before the subscription update is observed: report Ready first, keep the order. */
    private suspend fun deliver(session: PeripheralSession, bytes: ByteArray) {
        val entry = stateLock.withLock { sessions[session.id.value] }
            ?: ServerSession(session).also { stateLock.withLock { sessions[session.id.value] = it } }
        // A write from the central proves it is connected now. After a quick reconnect iOS may still show the
        // old subscription state (device run 2026-12-01: the HELLO arrived on a session with no link and got no
        // answer), so the write opens the link even when the subscription flag lags; if the central is not
        // subscribed after all, our HELLO notification fails and the link ends as before.
        reportReady(entry)
        emit(RadioEvent.SegmentReceived(RadioDeviceRef.Session(session.id.value), bytes))
    }

    // --- both roles --------------------------------------------------------------------------------

    override fun disconnect(ref: RadioDeviceRef) {
        scope.launch {
            when (ref) {
                is RadioDeviceRef.Remote -> {
                    val target = stateLock.withLock { centrals[ref.id]?.peripheral }
                        ?: engine.peripherals.value.firstOrNull { it.uuid == ref.id }
                    target?.let { runCatching { engine.disconnect(it) } }
                    // Some stacks never call back for a connect that did not complete.
                    centralGone(ref.id)
                }
                is RadioDeviceRef.Session -> {
                    val session = stateLock.withLock { sessions[ref.id]?.session }
                    session?.let { runCatching { it.disconnect() } }
                    serverSessionGone(ref.id)
                }
            }
        }
    }

    override suspend fun write(ref: RadioDeviceRef, segment: ByteArray): WriteResult = when (ref) {
        is RadioDeviceRef.Remote -> writeCentral(ref, segment)
        is RadioDeviceRef.Session -> notifySession(ref, segment)
    }

    private suspend fun writeCentral(ref: RadioDeviceRef.Remote, segment: ByteArray): WriteResult {
        val connection = stateLock.withLock { centrals[ref.id] } ?: return WriteResult.Disconnected
        if (!stateLock.withLock { connection.ready }) return WriteResult.Disconnected
        val key = CharacteristicWriteKey(ref.id, CharacteristicWriteType.WithoutResponse)
        repeat(MAX_WRITE_ATTEMPTS) {
            // Looked up per write for the same reason as in subscribe().
            val peripheral = stateLock.withLock { connection.peripheral }
            val rx = current(peripheral, GattProfile.RX) ?: return WriteResult.Disconnected
            val result = runCatching {
                engine.writeCharacteristic(peripheral, rx, segment, CharacteristicWriteType.WithoutResponse)
            }.getOrElse { return WriteResult.Failed(it::class.simpleName ?: "write") }
            when (result) {
                CharacteristicWriteResult.Sent -> return WriteResult.Sent
                CharacteristicWriteResult.Backpressured -> withTimeoutOrNull(READY_WAIT_MS.milliseconds) {
                    engine.characteristicWriteCapabilities.first { it[key]?.ready == true }
                }
                CharacteristicWriteResult.Disconnected -> return WriteResult.Disconnected
                is CharacteristicWriteResult.PayloadTooLarge -> return WriteResult.Failed("payload too large")
                CharacteristicWriteResult.Unsupported -> return WriteResult.Failed("unsupported")
                is CharacteristicWriteResult.Failed -> return WriteResult.Failed("write failed")
            }
        }
        return WriteResult.Failed("backpressured")
    }

    private suspend fun notifySession(ref: RadioDeviceRef.Session, segment: ByteArray): WriteResult {
        val session = stateLock.withLock { sessions[ref.id]?.session } ?: return WriteResult.Disconnected
        repeat(MAX_WRITE_ATTEMPTS) {
            val epoch = peripheral.notificationReadinessState.value
            when (val result = runCatching { session.notify(TX_ID, segment) }.getOrElse {
                return WriteResult.Failed(it::class.simpleName ?: "notify")
            }) {
                NotificationResult.Sent -> return WriteResult.Sent
                NotificationResult.Busy -> withTimeoutOrNull(READY_WAIT_MS.milliseconds) {
                    peripheral.notificationReadinessState.first { it != epoch }
                }
                NotificationResult.Disconnected -> return WriteResult.Disconnected
                NotificationResult.Unsupported -> return WriteResult.Failed("unsupported")
                is NotificationResult.Failed -> return WriteResult.Failed("notify failed: ${result.cause::class.simpleName}")
            }
        }
        return WriteResult.Failed("busy")
    }

    private suspend fun emit(event: RadioEvent) {
        eventChannel.send(event)
    }

    /** Subscribes to [flow] before [trigger] runs, so a fast callback cannot be missed. */
    private suspend fun <T> awaitAfter(flow: Flow<T>, trigger: suspend () -> Unit, predicate: (T) -> Boolean): T =
        coroutineScope {
            val waiter = async(start = CoroutineStart.UNDISPATCHED) { flow.first(predicate) }
            trigger()
            waiter.await()
        }

    private companion object {
        const val TAG = "BleRadio"
        const val EVENT_BUFFER = 1_024
        const val SIGHTING_THROTTLE_MS = 2_000L
        const val CONNECT_TIMEOUT_MS = 10_000L
        const val SETUP_TIMEOUT_MS = 15_000L
        const val MTU_WAIT_MS = 2_000L
        const val AUTO_DISCOVERY_WAIT_MS = 5_000L
        const val SCAN_REFRESH_MS = 25 * 60_000L
        const val SCAN_RESTART_GAP_MS = 500L
        const val SUBSCRIBE_ATTEMPTS = 4
        const val SUBSCRIBE_RETRY_MS = 300L
        const val READY_WAIT_MS = 5_000L
        const val MAX_WRITE_ATTEMPTS = 20
        const val REQUESTED_MTU = 517
        const val DEFAULT_ATT_PAYLOAD = 20
        const val MAX_SEGMENT = 512
        val TX_ID = GattCharacteristicId(GattProfile.TX)
    }
}
