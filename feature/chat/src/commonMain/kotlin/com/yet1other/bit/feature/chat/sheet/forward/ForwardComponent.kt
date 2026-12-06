package com.yet1other.bit.feature.chat.sheet.forward

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.domain.chat.MessageKey
import com.yet1other.bit.feature.chat.ChatComponent

/**
 * Forward to (Chat.dc.html "forward", "forward-photo"): what is forwarded, a search field, then people and groups
 * with a checkbox each, and "Send to 1 chat".
 *
 * Beyond the code (M4 Forward; groups are M6, photos M7). No Default yet: forwarding text could be built today
 * from `ChatRepository.chats()` and `sendText`, but the lead keeps it Preview only until M4.
 */
interface ForwardComponent {
    val model: Value<Model>

    fun onQueryChanged(query: String)

    /** Checks or unchecks a target; nothing for one that is not [Target.available]. */
    fun onTargetClicked(chat: ChatId)

    fun onSendClicked()

    fun onDismissed()

    data class Model(
        /** chat_bubble with the quoted text, or image "Photo · 800 KB". */
        val body: ChatComponent.Body,
        val query: String,
        /** Filtered by [query]. */
        val targets: List<Target>,
        /** "Send to 1 chat". */
        val checked: Int,
        val canSend: Boolean,
    )

    data class Target(
        val chat: ChatId,
        val kind: TargetKind,
        val name: String,
        /** "N", "CB". */
        val initials: String,
        val colorIndex: Int?,
        val reach: TargetReach,
        /** False: 38 % opacity, not checkable, "Not available" for the screen reader. */
        val available: Boolean,
        val checked: Boolean,
    )

    enum class TargetKind { Person, Group }

    /** The line under the name, with its icon. */
    sealed interface TargetReach {
        /** radar "Nearby". */
        data object Nearby : TargetReach

        /** link_off "Out of range. Waits in the Outbox." */
        data object WaitsInOutbox : TargetReach

        /** link_off "Out of range. Photos go only to people nearby." (not available). */
        data object PhotosOnlyNearby : TargetReach

        /** group "8 members". */
        data class Members(val count: Int) : TargetReach

        /** group "4 members in range get it" (a photo to a group). */
        data class MembersInRange(val count: Int) : TargetReach
    }

    sealed interface Output {
        data object Dismissed : Output

        /** Forwarded to [chats]; the parent shows "Forwarded to Nino". */
        data class Sent(val chats: List<ChatId>) : Output
    }

    fun interface Factory {
        /** [keys]: the messages to forward, in list order. */
        operator fun invoke(
            componentContext: ComponentContext,
            chat: ChatId,
            keys: List<MessageKey>,
            onOutput: (Output) -> Unit,
        ): ForwardComponent
    }
}
