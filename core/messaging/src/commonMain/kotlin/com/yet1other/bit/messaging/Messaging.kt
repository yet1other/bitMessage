package com.yet1other.bit.messaging

import com.yet1other.bit.transport.PeerId
import kotlinx.coroutines.flow.StateFlow

/** What `:core:data` uses: send a text, see who is nearby. */
interface Messaging {
    /** Peers with a Ready link now (M1 reachability; the peer directory of M3 replaces it). */
    val nearby: StateFlow<Set<PeerId>>

    /**
     * Commits the message and its Outbox entry in one transaction (ADR-009); the UI shows it only after this
     * returns. Delivery continues in the background, also across restarts.
     */
    suspend fun sendText(chatId: Long, text: String): SendTextResult

    /** The private chat with [peer] (created when missing). */
    suspend fun chatWith(peer: PeerId): Long
}

sealed interface SendTextResult {
    data class Committed(val id: MessageId) : SendTextResult
    data object NoSuchChat : SendTextResult
    data object Invalid : SendTextResult
}

/** Starts and stops the whole stack (architecture §2.5). M1: started once per process, in the foreground. */
interface MeshRuntime {
    val mode: StateFlow<RuntimeMode>

    /** Idempotent. Opens the vault, then builds and starts the stack. */
    fun start()
}

/** M1 modes of architecture §7.2 (Background and Wiping come with M8 and M9). */
enum class RuntimeMode { Stopped, Starting, Locked, Foreground, Failed }
