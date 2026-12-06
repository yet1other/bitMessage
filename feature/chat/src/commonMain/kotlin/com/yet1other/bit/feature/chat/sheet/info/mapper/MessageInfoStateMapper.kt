package com.yet1other.bit.feature.chat.sheet.info.mapper

import com.yet1other.bit.feature.chat.ChatComponent
import com.yet1other.bit.feature.chat.mapper.momentOf
import com.yet1other.bit.feature.chat.mapper.toStatus
import com.yet1other.bit.feature.chat.sheet.info.MessageInfoComponent
import com.yet1other.bit.feature.chat.sheet.info.store.MessageInfoStore
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** No per-step times, transport or path: the domain keeps one time and the status per message. */
internal fun MessageInfoStore.State.toModel(zone: TimeZone, now: Instant): MessageInfoComponent.Model {
    val today = now.toLocalDateTime(zone).date
    val found = message
    return MessageInfoComponent.Model(
        body = found?.let { ChatComponent.Body.Text(it.text) },
        mine = found?.mine == true,
        status = found?.status?.toStatus(),
        at = found?.let { momentOf(it.at, zone, today) },
        steps = emptyList(),
        transport = null,
        path = null,
    )
}
