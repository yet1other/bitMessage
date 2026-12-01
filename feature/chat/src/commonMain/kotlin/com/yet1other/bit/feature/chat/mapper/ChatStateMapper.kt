package com.yet1other.bit.feature.chat.mapper

import com.yet1other.bit.domain.chat.ChatMessage
import com.yet1other.bit.domain.chat.MessageText
import com.yet1other.bit.feature.chat.ChatComponent
import com.yet1other.bit.feature.chat.store.ChatStore
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

internal fun ChatStore.State.toModel(zone: TimeZone) = ChatComponent.Model(
    peerCode = header?.peerCode.orEmpty(),
    nearby = header?.nearby == true,
    encrypted = header?.encrypted == true,
    messages = messages.map { it.toRow(zone) },
    text = text,
    canSend = !committing && MessageText.normalize(text) != null,
)

private fun ChatMessage.toRow(zone: TimeZone) = ChatComponent.Message(
    key = key,
    text = text,
    mine = mine,
    status = status,
    time = at.toLocalDateTime(zone).let { "${it.hour.toString().padStart(2, '0')}:${it.minute.toString().padStart(2, '0')}" },
)
