package com.yet1other.bit.feature.chat

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.domain.chat.DeliveryStatus
import com.yet1other.bit.domain.chat.MessageKey

/** For Compose previews and UI tests. */
class PreviewChatComponent(
    model: ChatComponent.Model = ChatComponent.Model(
        peerCode = "3F2A",
        nearby = true,
        encrypted = true,
        messages = listOf(
            ChatComponent.Message(MessageKey("1"), "Are you at the station?", mine = false, status = null, time = "14:01"),
            ChatComponent.Message(MessageKey("2"), "On my way", mine = true, status = DeliveryStatus.Delivered, time = "14:02"),
            ChatComponent.Message(MessageKey("3"), "Five minutes", mine = true, status = DeliveryStatus.Sent, time = "14:03"),
            ChatComponent.Message(MessageKey("4"), "Wait at the gate", mine = true, status = DeliveryStatus.Sending, time = "14:04"),
        ),
        text = "",
        canSend = false,
    ),
) : ChatComponent {
    override val model: Value<ChatComponent.Model> = MutableValue(model)
    override fun onTextChanged(text: String) = Unit
    override fun onSendClicked() = Unit
    override fun onBackClicked() = Unit
}
