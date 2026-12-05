package com.yet1other.bit.feature.groupchat.menu.group

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.feature.groupchat.menu.group.GroupMenuComponent.Item
import com.yet1other.bit.feature.groupchat.menu.group.GroupMenuComponent.Output

/** For Compose previews and UI tests. [muted] picks the "Unmute when muted" frame of Groupmgmt-states. */
class PreviewGroupMenuComponent(
    muted: Boolean = false,
    items: List<Item> = listOf(Item.Members, if (muted) Item.Unmute else Item.Mute, Item.Archive, Item.Leave),
    private val onOutput: (Output) -> Unit = {},
) : GroupMenuComponent {
    override val model: Value<GroupMenuComponent.Model> = MutableValue(GroupMenuComponent.Model(items))

    override fun onItemClicked(item: Item) = onOutput(Output.Picked(item))

    override fun onDismissed() = onOutput(Output.Dismissed)
}
