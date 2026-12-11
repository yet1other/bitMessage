package com.yet1other.bit.feature.chat.menu.message

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.feature.chat.ChatComponent
import com.yet1other.bit.feature.chat.QuickReaction
import com.yet1other.bit.feature.chat.menu.message.MessageMenuComponent.MessageAction
import com.yet1other.bit.feature.chat.menu.message.MessageMenuComponent.Output
import dev.zacsweers.metro.Inject

/** What the domain can do today: Reply, Copy (text), Info and Select. No reaction row until REACTION (M4). */
internal class DefaultMessageMenuComponent(
    componentContext: ComponentContext,
    bubble: MessageMenuComponent.Bubble,
    private val onOutput: (Output) -> Unit,
) : MessageMenuComponent, ComponentContext by componentContext {

    override val model: Value<MessageMenuComponent.Model> = MutableValue(
        MessageMenuComponent.Model(
            bubble = bubble,
            reactions = emptyList(),
            moreReactions = false,
            actions = actionsOf(bubble),
        ),
    )

    override fun onReactionClicked(reaction: QuickReaction) = Unit

    override fun onMoreReactionsClicked() = Unit

    override fun onActionClicked(action: MessageAction) {
        if (action in model.value.actions) onOutput(Output.ActionClicked(action))
    }

    override fun onDismissed() = onOutput(Output.Dismissed)

    companion object {
        internal fun actionsOf(bubble: MessageMenuComponent.Bubble): List<MessageAction> = listOfNotNull(
            MessageAction.Reply,
            MessageAction.Copy.takeIf { bubble.body is ChatComponent.Body.Text },
            MessageAction.Info,
            MessageAction.Select,
        )
    }
}

@Inject
internal class DefaultMessageMenuComponentFactory : MessageMenuComponent.Factory {
    override fun invoke(
        componentContext: ComponentContext,
        bubble: MessageMenuComponent.Bubble,
        onOutput: (Output) -> Unit,
    ): MessageMenuComponent = DefaultMessageMenuComponent(componentContext, bubble, onOutput)
}
