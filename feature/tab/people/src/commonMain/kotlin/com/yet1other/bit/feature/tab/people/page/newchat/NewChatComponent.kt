package com.yet1other.bit.feature.tab.people.page.newchat

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.feature.tab.people.PeopleComponent

/**
 * C8 New chat, a full-screen page from the Home FAB: Close, the title, "Search people in this area", the New group
 * row, the Scan QR code row ("Start a verified private chat") and "In this area now · 4". A person opens the chat.
 *
 * Beyond the code: no people API until M3 (the peers in the area with nicknames and hops). There is no Default; the
 * Home FAB does not offer New chat until then (ChatsComponent.Model.fab), and ChatsPanel hosts this page once it
 * has a Default. [PreviewNewChatComponent] draws the design.
 */
interface NewChatComponent {
    val model: Value<Model>

    fun onSearchChanged(query: String)

    fun onPersonClicked(chat: ChatId)

    fun onNewGroupClicked()

    fun onScanQrCodeClicked()

    fun onCloseClicked()

    data class Model(
        val query: String,
        /** The people in the area now; when empty the page shows "No one in this area now". */
        val people: List<PeopleComponent.Person>,
        /** The New group row (M6). */
        val canCreateGroup: Boolean,
        /** The Scan QR code row (M5). */
        val canScanQrCode: Boolean,
    )

    sealed interface Output {
        data object Close : Output
        data class OpenChat(val chat: ChatId) : Output
        data object NewGroup : Output
        data object ScanQrCode : Output
    }

    fun interface Factory {
        operator fun invoke(componentContext: ComponentContext, onOutput: (Output) -> Unit): NewChatComponent
    }
}
