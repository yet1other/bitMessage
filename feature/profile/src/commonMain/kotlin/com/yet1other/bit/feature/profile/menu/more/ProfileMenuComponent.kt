package com.yet1other.bit.feature.profile.menu.more

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.domain.chat.ChatId

/**
 * The profile's more-options menu (Profile.dc.html "menu-paired"): link_off "Unpair fast transfer". Only while
 * paired for fast transfer (M10). No Default.
 */
interface ProfileMenuComponent {
    val model: Value<Model>

    fun onItemClicked(item: ProfileMenuItem)

    fun onDismissed()

    data class Model(val items: List<ProfileMenuItem>)

    enum class ProfileMenuItem { UnpairFastTransfer }

    sealed interface Output {
        data object Dismissed : Output

        data class ItemClicked(val item: ProfileMenuItem) : Output
    }

    fun interface Factory {
        operator fun invoke(componentContext: ComponentContext, chat: ChatId, onOutput: (Output) -> Unit): ProfileMenuComponent
    }
}
