package com.yet1other.bit.feature.profile

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.router.slot.ChildSlot
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.operator.map
import com.arkivanov.mvikotlin.core.instancekeeper.getStore
import com.yet1other.bit.common.decompose.asValue
import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.feature.profile.ProfileComponent.Dialog
import com.yet1other.bit.feature.profile.ProfileComponent.Menu
import com.yet1other.bit.feature.profile.ProfileComponent.Output
import com.yet1other.bit.feature.profile.ProfileComponent.Page
import com.yet1other.bit.feature.profile.ProfileComponent.ProfileAction
import com.yet1other.bit.feature.profile.mapper.toModel
import com.yet1other.bit.feature.profile.store.ProfileStoreFactory
import dev.zacsweers.metro.Inject

/**
 * The profile as M2 can show it: code, colour, reach and Message. The menu, the block dialog and the verification
 * page have no Default yet (M5, M10), so their slots stay empty.
 */
internal class DefaultProfileComponent(
    componentContext: ComponentContext,
    storeFactory: ProfileStoreFactory,
    private val chat: ChatId,
    private val onOutput: (Output) -> Unit,
) : ProfileComponent, ComponentContext by componentContext {

    private val store = instanceKeeper.getStore { storeFactory.create(chat) }

    override val model: Value<ProfileComponent.Model> = store.asValue().map { it.toModel() }

    override val menuSlot: Value<ChildSlot<*, Menu>> = MutableValue(ChildSlot<Any, Menu>())

    override val dialogSlot: Value<ChildSlot<*, Dialog>> = MutableValue(ChildSlot<Any, Dialog>())

    override val pageSlot: Value<ChildSlot<*, Page>> = MutableValue(ChildSlot<Any, Page>())

    override fun onBackClicked() = onOutput(Output.Back)

    override fun onActionClicked(action: ProfileAction) {
        val button = model.value.actions.firstOrNull { it.action == action } ?: return
        if (!button.enabled) return
        when (action) {
            ProfileAction.Message -> onOutput(Output.OpenChat(chat))
            ProfileAction.Favorite, ProfileAction.Verify -> Unit
        }
    }

    override fun onFastTransferClicked() = Unit

    override fun onBlockClicked() = Unit

    override fun onMoreClicked() = Unit
}

@Inject
internal class DefaultProfileComponentFactory(
    private val storeFactory: ProfileStoreFactory,
) : ProfileComponent.Factory {
    override fun invoke(componentContext: ComponentContext, chat: ChatId, onOutput: (Output) -> Unit): ProfileComponent =
        DefaultProfileComponent(componentContext, storeFactory, chat, onOutput)
}
