package com.yet1other.bit.feature.tab.settings.page.notifications

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value

/**
 * For Compose previews and UI tests: all on, the lock screen text off. [textOnLockScreen]: null draws the iPhone
 * note. Interactive: the switches flip.
 */
class PreviewNotificationsComponent(textOnLockScreen: Boolean? = false) : NotificationsComponent {
    private val state = MutableValue(
        NotificationsComponent.Model(
            messages = true,
            groups = true,
            reactions = true,
            textOnLockScreen = textOnLockScreen,
            canOpenSystemSettings = true,
        ),
    )
    override val model: Value<NotificationsComponent.Model> = state

    override fun onMessagesToggled() = update { copy(messages = !messages) }
    override fun onGroupsToggled() = update { copy(groups = !groups) }
    override fun onReactionsToggled() = update { copy(reactions = !reactions) }
    override fun onTextOnLockScreenToggled() = update { copy(textOnLockScreen = textOnLockScreen?.not()) }
    override fun onSystemSettingsClicked() = Unit
    override fun onBackClicked() = Unit

    private fun update(transform: NotificationsComponent.Model.() -> NotificationsComponent.Model) {
        state.value = state.value.transform()
    }
}
