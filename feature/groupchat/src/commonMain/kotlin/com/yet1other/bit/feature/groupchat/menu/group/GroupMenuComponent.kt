package com.yet1other.bit.feature.groupchat.menu.group

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value

/**
 * B2 group menu (More options in the C4 top bar): Members, Mute or Unmute, Archive, Leave group. No search in
 * chat in v1 (pass 4). The parent builds [Model.items] from what the group can do now, so the UI draws only
 * those; a pick goes to the parent, which closes the menu.
 *
 * No Default yet: it comes with GroupComponent's Default in **M6**. It has no state of its own (no store).
 */
interface GroupMenuComponent {
    val model: Value<Model>

    fun onItemClicked(item: Item)

    /** Scrim tap or back. */
    fun onDismissed()

    data class Model(val items: List<Item>)

    /** Icons: group, notifications_off, notifications_active, archive, logout. */
    enum class Item { Members, Mute, Unmute, Archive, Leave }

    sealed interface Output {
        data class Picked(val item: Item) : Output

        data object Dismissed : Output
    }

    fun interface Factory {
        operator fun invoke(
            componentContext: ComponentContext,
            items: List<Item>,
            onOutput: (Output) -> Unit,
        ): GroupMenuComponent
    }
}
