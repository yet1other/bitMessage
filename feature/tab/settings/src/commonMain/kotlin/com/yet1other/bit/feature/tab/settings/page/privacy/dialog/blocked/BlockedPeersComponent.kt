package com.yet1other.bit.feature.tab.settings.page.privacy.dialog.blocked

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.feature.tab.settings.page.PeerItem

/**
 * The Blocked peers dialog: "Blocked peers cannot send you messages.", each peer with Unblock, "No blocked peers."
 * when empty, and Done. Beyond the code with blocking (M5); no Default.
 */
interface BlockedPeersComponent {
    val model: Value<Model>

    fun onUnblockClicked(chat: ChatId)

    fun onDoneClicked()

    data class Model(val peers: List<PeerItem>)

    sealed interface Output {
        data object Done : Output
    }

    fun interface Factory {
        operator fun invoke(componentContext: ComponentContext, onOutput: (Output) -> Unit): BlockedPeersComponent
    }
}
