package com.yet1other.bit.feature.home.mapper

import com.yet1other.bit.domain.chat.ChatSummary
import com.yet1other.bit.feature.home.HomeComponent
import com.yet1other.bit.feature.home.store.HomeStore
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

internal fun HomeStore.State.toModel(zone: TimeZone) = HomeComponent.Model(
    rows = chats.map { it.toRow(zone) },
)

private fun ChatSummary.toRow(zone: TimeZone) = HomeComponent.Row(
    id = id,
    peerCode = peerCode,
    nearby = nearby,
    preview = lastMessage?.text,
    previewMine = lastMessage?.mine == true,
    status = lastMessage?.status,
    time = (lastMessage?.at ?: lastActivity).toLocalDateTime(zone).let {
        "${it.hour.toString().padStart(2, '0')}:${it.minute.toString().padStart(2, '0')}"
    },
)
