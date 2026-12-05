package com.yet1other.bit.feature.profile.dialog.block

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.domain.chat.ChatId

/**
 * "Block Sam?" (Profile.dc.html "block-confirm"): "Sam cannot send you messages. You can unblock Sam in Settings,
 * Privacy.", Cancel and Block. M5: no Default.
 */
interface BlockPeerComponent {
    val model: Value<Model>

    fun onBlockClicked()

    /** Cancel, the scrim or back. */
    fun onCancelClicked()

    /** [nickname] null: the UI names the peer by [code]. */
    data class Model(val nickname: String?, val code: String)

    sealed interface Output {
        data object Blocked : Output

        data object Cancelled : Output
    }

    fun interface Factory {
        operator fun invoke(componentContext: ComponentContext, chat: ChatId, onOutput: (Output) -> Unit): BlockPeerComponent
    }
}
