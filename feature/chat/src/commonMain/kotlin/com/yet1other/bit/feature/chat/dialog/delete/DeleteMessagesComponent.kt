package com.yet1other.bit.feature.chat.dialog.delete

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.domain.chat.MessageKey
import com.yet1other.bit.feature.chat.PeerName

/**
 * Delete on this phone (Chat.dc.html "delete-confirm"): "Delete this message on this phone?" / "Delete 2 messages
 * on this phone?", "It stays on Sam's phone. You cannot undo this." / "They stay …", Cancel and Delete (error).
 * After it the chat shows "Message deleted on this phone" / "2 messages deleted on this phone".
 *
 * Beyond the code (M4: the domain cannot delete a message yet). No Default.
 */
interface DeleteMessagesComponent {
    val model: Value<Model>

    fun onDeleteClicked()

    /** Cancel, the scrim or back. */
    fun onCancelClicked()

    data class Model(
        val count: Int,
        /** Whose phone keeps the messages. */
        val peer: PeerName,
    )

    sealed interface Output {
        data object Deleted : Output

        data object Cancelled : Output
    }

    fun interface Factory {
        operator fun invoke(
            componentContext: ComponentContext,
            chat: ChatId,
            keys: List<MessageKey>,
            onOutput: (Output) -> Unit,
        ): DeleteMessagesComponent
    }
}
