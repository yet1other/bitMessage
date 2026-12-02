package com.yet1other.bit.feature.tab.chats

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.domain.chat.DeliveryStatus

/** C2 Chats (Home), M1 form: one row per private chat (sections, network chip and swipes come with M3). */
interface ChatsComponent {
    val model: Value<Model>

    fun onChatClicked(id: ChatId)

    data class Model(
        val rows: List<Row>,
    )

    data class Row(
        val id: ChatId,
        val peerCode: String,
        val nearby: Boolean,
        /** Null when the chat has no message yet. */
        val preview: String?,
        val previewMine: Boolean,
        /** Own last message only. */
        val status: DeliveryStatus?,
        val time: String,
    )

    sealed interface Output {
        data class OpenChat(val id: ChatId) : Output
    }

    fun interface Factory {
        operator fun invoke(componentContext: ComponentContext, onOutput: (Output) -> Unit): ChatsComponent
    }
}
