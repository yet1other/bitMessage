package com.yet1other.bit.feature.live

import kotlin.jvm.JvmInline
import kotlinx.serialization.Serializable

/**
 * The author of a Live area message as the UI knows them; opaque (the hex of the sender's fingerprint, which
 * signs every LIVE_MESSAGE, ADR-011). The domain has no peer key yet, so the feature keeps its own.
 */
@Serializable
@JvmInline
value class PeerKey(val value: String)
