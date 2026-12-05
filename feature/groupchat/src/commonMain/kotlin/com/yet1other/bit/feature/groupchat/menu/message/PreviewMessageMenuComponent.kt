package com.yet1other.bit.feature.groupchat.menu.message

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.domain.chat.MessageKey
import com.yet1other.bit.feature.groupchat.menu.message.MessageMenuComponent.Action
import com.yet1other.bit.feature.groupchat.menu.message.MessageMenuComponent.Output

/** For Compose previews and UI tests. The default is the drawn "Group: message actions" frame (Ana's message). */
class PreviewMessageMenuComponent(
    model: MessageMenuComponent.Model = MessageMenuComponent.Model(
        message = MessageKey("g1"),
        from = "Ana",
        text = "Water point moved to the east side",
        photos = 0,
        time = "14:20",
        actions = Action.entries,
    ),
    private val onOutput: (Output) -> Unit = {},
) : MessageMenuComponent {
    override val model: Value<MessageMenuComponent.Model> = MutableValue(model)

    override fun onActionClicked(action: Action) = onOutput(Output.Picked(model.value.message, action))

    override fun onDismissed() = onOutput(Output.Dismissed)
}
