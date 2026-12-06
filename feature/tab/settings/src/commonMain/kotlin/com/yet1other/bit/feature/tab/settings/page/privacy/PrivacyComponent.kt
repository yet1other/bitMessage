package com.yet1other.bit.feature.tab.settings.page.privacy

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.router.slot.ChildSlot
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.feature.tab.settings.page.PeerItem
import com.yet1other.bit.feature.tab.settings.page.privacy.dialog.blocked.BlockedPeersComponent

/**
 * C10 Privacy and security: Read receipts (switch), Blocked peers (opens the list dialog), Verified peers (each opens
 * the profile).
 *
 * Beyond the code: read receipts come with M4 (Read status), blocking and verification with M5. There is no Default;
 * the Settings list shows no Privacy row until then. [PreviewPrivacyComponent] draws the design.
 */
interface PrivacyComponent {
    val model: Value<Model>

    val dialogSlot: Value<ChildSlot<*, Dialog>>

    fun onReadReceiptsToggled()

    fun onBlockedClicked()

    fun onVerifiedPeerClicked(chat: ChatId)

    fun onBackClicked()

    fun onDialogDismissed()

    data class Model(
        val readReceipts: Boolean,
        /** The Blocked peers row: "1 peer" or "None". */
        val blocked: Int,
        val verified: List<PeerItem>,
    )

    sealed interface Dialog {
        class Blocked(val component: BlockedPeersComponent) : Dialog
    }

    sealed interface Output {
        data object Back : Output
        data class OpenProfile(val chat: ChatId) : Output
    }

    fun interface Factory {
        operator fun invoke(componentContext: ComponentContext, onOutput: (Output) -> Unit): PrivacyComponent
    }
}
