package com.yet1other.bit.feature.tab.settings.page.privacy.dialog.blocked

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.feature.tab.settings.page.PeerItem
import kotlinx.datetime.LocalDate

/** For Compose previews and UI tests: Alex, blocked 10 Nov; Unblock empties the list. [empty]: "No blocked peers." */
class PreviewBlockedPeersComponent(empty: Boolean = false) : BlockedPeersComponent {
    private val state = MutableValue(
        BlockedPeersComponent.Model(
            peers = if (empty) emptyList() else listOf(PeerItem(ChatId(9), "Alex", "A", 3, LocalDate(2026, 11, 10))),
        ),
    )
    override val model: Value<BlockedPeersComponent.Model> = state

    override fun onUnblockClicked(chat: ChatId) {
        state.value = state.value.copy(peers = state.value.peers.filterNot { it.chat == chat })
    }

    override fun onDoneClicked() = Unit
}
