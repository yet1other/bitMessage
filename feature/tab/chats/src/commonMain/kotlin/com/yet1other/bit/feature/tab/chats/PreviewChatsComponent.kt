package com.yet1other.bit.feature.tab.chats

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.domain.chat.DeliveryStatus

/** For Compose previews and UI tests. */
class PreviewChatsComponent(
    rows: List<ChatsComponent.Row> = listOf(
        ChatsComponent.Row(ChatId(1), "3F2A", nearby = true, preview = "On my way", previewMine = true,
            status = DeliveryStatus.Delivered, time = "14:04"),
        ChatsComponent.Row(ChatId(2), "91C0", nearby = false, preview = "See you at the gate", previewMine = false,
            status = null, time = "12:30"),
    ),
) : ChatsComponent {
    override val model: Value<ChatsComponent.Model> = MutableValue(ChatsComponent.Model(rows))
    override fun onChatClicked(id: ChatId) = Unit
}
