package com.yet1other.bit.feature.groupchat.menu.message

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.domain.chat.MessageKey

/**
 * B1 message actions in a group (long press: the bubble lifts, the rest dims, the menu opens). The same list as a
 * private chat without the emoji row: reactions exist in private chats only (pass 4). Every action is also a
 * screen-reader custom action on the bubble.
 *
 * [Model.actions] holds what the group can do now; the parent handles a pick and closes the menu. Copy: the UI
 * puts [Model.text] on the clipboard itself (Android 13+ shows the system preview, iPhone a "Copied" snackbar),
 * then calls [onActionClicked].
 *
 * No Default yet: **M6** with the group chat. Reply needs `reply_to` (M4); Forward, Info and Delete on this phone
 * are drawn for private chats only (their group screens are not designed yet), so the Default leaves them out of
 * [Model.actions] until the group has those children. No store.
 */
interface MessageMenuComponent {
    val model: Value<Model>

    fun onActionClicked(action: Action)

    /** Scrim tap or back. */
    fun onDismissed()

    /**
     * The lifted bubble and the menu. [from] null = your message. [text] null for an album, which shows
     * [photos] instead ("3 photos").
     */
    data class Model(
        val message: MessageKey,
        val from: String?,
        val text: String?,
        val photos: Int,
        val time: String,
        val actions: List<Action>,
    )

    /** Icons: reply, content_copy, forward, info, delete (error colour). */
    enum class Action { Reply, Copy, Forward, Info, DeleteOnThisPhone }

    sealed interface Output {
        data class Picked(val message: MessageKey, val action: Action) : Output

        data object Dismissed : Output
    }

    fun interface Factory {
        operator fun invoke(
            componentContext: ComponentContext,
            message: MessageKey,
            onOutput: (Output) -> Unit,
        ): MessageMenuComponent
    }
}
