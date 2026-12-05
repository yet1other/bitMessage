package com.yet1other.bit.feature.chat

/**
 * How the UI names a peer: the [nickname] when the app knows it, else the [code] ("Peer 3F2A"). Nicknames come
 * with announces in M3 (ADR-029); until then [nickname] is null in Default components.
 */
data class PeerName(
    val nickname: String?,
    /** The first 2 fingerprint bytes in hex ("3F2A"). */
    val code: String,
)
