package com.yet1other.bit.feature.groupchat

import kotlin.jvm.JvmInline
import kotlinx.serialization.Serializable

/**
 * One group member as the UI knows them; opaque (the hex of the member's fingerprint in the signed roster,
 * ADR-012). The domain has no group types yet (M6), so the feature keeps its own key.
 */
@Serializable
@JvmInline
value class MemberKey(val value: String)
