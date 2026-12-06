package com.yet1other.bit.feature.chat.menu.chat

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value

/**
 * The chat's more-options menu under the top bar (Chat.dc.html "menu", "muted-menu").
 *
 * In the code (M2): [ChatMenuItem.ViewProfile]. Beyond the code, filled only by [PreviewChatMenuComponent]: Mute
 * and Unmute (a chat flag, M4), Clear history on this phone (M4), Block (M5). No search in a chat.
 */
interface ChatMenuComponent {
    val model: Value<Model>

    fun onItemClicked(item: ChatMenuItem)

    /** The scrim, back or Escape. */
    fun onDismissed()

    /** [items] in design order. */
    data class Model(val items: List<ChatMenuItem>)

    enum class ChatMenuItem {
        /** person "View profile". */
        ViewProfile,

        /** notifications_off "Mute". */
        Mute,

        /** notifications_active "Unmute". */
        Unmute,

        /** delete_sweep "Clear history on this phone", error colour. */
        ClearHistory,

        /** block "Block". */
        Block,
    }

    sealed interface Output {
        data object Dismissed : Output

        data class ItemClicked(val item: ChatMenuItem) : Output
    }

    fun interface Factory {
        operator fun invoke(componentContext: ComponentContext, onOutput: (Output) -> Unit): ChatMenuComponent
    }
}
