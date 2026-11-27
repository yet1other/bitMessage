package com.yet1other.bit.transport

import com.yet1other.bit.common.state.StateOwner
import com.yet1other.bit.transport.link.LinkEvent
import com.yet1other.bit.transport.link.LinkManagerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** Owns every link: discovery, role choice, duplicate detection, reconnect, teardown (architecture §2.1). */
interface LinkManager : StateOwner<LinkManagerState, LinkEvent> {
    /** Ready links only. Each has its own bounded queues; a slow link never blocks another. */
    val links: StateFlow<Map<LinkId, LinkInfo>>

    /** Whole frames from Ready links, Control frames excluded (the manager consumes them). */
    val inbound: Flow<InboundFrame>

    /** Never suspends. [TrafficClass] picks the queue and its bound (architecture §8.5). */
    fun send(link: LinkId, channel: Channel, frame: ByteArray, cls: TrafficClass): SendResult

    /** Starts scanning, advertising and the radio event loop. Idempotent. */
    fun start()

    /** Closes every link (2 s drain) and stops the radio. */
    fun stop()
}

/** Creates the link manager of one runtime run: the identity is known only after the vault opened. */
fun interface LinkManagerFactory {
    fun create(self: PeerId, scope: CoroutineScope): LinkManager
}
