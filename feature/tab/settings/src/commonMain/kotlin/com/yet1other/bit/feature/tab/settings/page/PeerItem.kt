package com.yet1other.bit.feature.tab.settings.page

import com.yet1other.bit.domain.chat.ChatId
import kotlinx.datetime.LocalDate

/** A peer in a settings list: "Sam K. · Verified 12 Nov", "Paired 12 Nov", "Blocked 10 Nov". */
data class PeerItem(
    val chat: ChatId,
    val name: String,
    val initial: String,
    /** Identity colour 0..7; null when unknown. */
    val colorIndex: Int?,
    /** When it was verified, paired or blocked. */
    val since: LocalDate,
)
