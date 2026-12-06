package com.yet1other.bit.feature.tab.settings.page.notifications

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value

/**
 * C10 Notifications: Messages, Groups and Reactions (switches); Privacy: Text on lock screen (Android) or "Previews
 * on lock screen · Set by iPhone"; the system notification settings; the notes on muted chats and background
 * delivery. Every notification is made on this phone.
 *
 * Beyond the code: notifications come with M8. There is no Default; the Settings list shows no Notifications row
 * until then. [PreviewNotificationsComponent] draws the design.
 */
interface NotificationsComponent {
    val model: Value<Model>

    fun onMessagesToggled()

    fun onGroupsToggled()

    fun onReactionsToggled()

    /** Only when [Model.textOnLockScreen] is not null. */
    fun onTextOnLockScreenToggled()

    /** Opens the platform's notification settings for this app. */
    fun onSystemSettingsClicked()

    fun onBackClicked()

    data class Model(
        val messages: Boolean,
        val groups: Boolean,
        val reactions: Boolean,
        /** Null where the system decides (iPhone): the row is a note instead of a switch. */
        val textOnLockScreen: Boolean?,
        val canOpenSystemSettings: Boolean,
    )

    sealed interface Output {
        data object Back : Output
    }

    fun interface Factory {
        operator fun invoke(componentContext: ComponentContext, onOutput: (Output) -> Unit): NotificationsComponent
    }
}
