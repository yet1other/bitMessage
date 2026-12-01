package com.yet1other.bit.feature.chat

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.domain.chat.DeliveryStatus
import com.yet1other.bit.domain.chat.MessageKey

/** C3 private chat, M2 form: header (nearby, lock), messages with Sending / Sent / Delivered, composer. */
interface ChatComponent {
    val model: Value<Model>

    fun onTextChanged(text: String)

    fun onSendClicked()

    fun onBackClicked()

    data class Model(
        val peerCode: String,
        val nearby: Boolean,
        /** An Established Noise session: the lock icon (§4.2). */
        val encrypted: Boolean,
        val messages: List<Message>,
        val text: String,
        val canSend: Boolean,
    )

    data class Message(
        val key: MessageKey,
        val text: String,
        val mine: Boolean,
        /** Own messages only. */
        val status: DeliveryStatus?,
        val time: String,
    )

    fun interface Factory {
        operator fun invoke(componentContext: ComponentContext, chat: ChatId, onBack: () -> Unit): ChatComponent
    }
}
