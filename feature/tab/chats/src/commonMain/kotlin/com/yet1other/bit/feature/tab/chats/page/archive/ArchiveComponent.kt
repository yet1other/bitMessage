package com.yet1other.bit.feature.tab.chats.page.archive

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.feature.tab.chats.ChatsComponent

/**
 * The Archived page over Home: a back button, the title "Archived", the note "A chat comes back to Chats when a new
 * message arrives. Muted chats stay here." and the archived rows (drawn like Home rows).
 *
 * Beyond the code: chats cannot be archived yet (no archive flag on ChatSummary, no archive API on ChatRepository).
 * There is no Default; [ChatsComponent.Model.archived] stays null, so Home never opens this page. The Default comes
 * with archive support (after M2, with pin and mute; see the report). [PreviewArchiveComponent] draws the design.
 */
interface ArchiveComponent {
    val model: Value<Model>

    fun onChatClicked(id: ChatId)

    /** Swipe right (Unarchive) or a custom action; [Model.actions] lists what is available. */
    fun onChatAction(id: ChatId, action: Action)

    fun onBackClicked()

    data class Model(
        val rows: List<ChatsComponent.Row>,
        val actions: Set<Action>,
    )

    enum class Action { Unarchive, Mute, Delete }

    sealed interface Output {
        data object Back : Output
        data class OpenChat(val id: ChatId) : Output
    }

    fun interface Factory {
        operator fun invoke(componentContext: ComponentContext, onOutput: (Output) -> Unit): ArchiveComponent
    }
}
