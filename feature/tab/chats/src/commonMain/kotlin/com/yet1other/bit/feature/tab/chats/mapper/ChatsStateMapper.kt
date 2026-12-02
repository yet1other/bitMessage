package com.yet1other.bit.feature.tab.chats.mapper

import com.yet1other.bit.domain.chat.ChatSummary
import com.yet1other.bit.feature.tab.chats.ChatsComponent
import com.yet1other.bit.feature.tab.chats.store.ChatsStore
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

internal fun ChatsStore.State.toModel(zone: TimeZone) = ChatsComponent.Model(
    rows = chats.map { it.toRow(zone) },
)

private fun ChatSummary.toRow(zone: TimeZone) = ChatsComponent.Row(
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
