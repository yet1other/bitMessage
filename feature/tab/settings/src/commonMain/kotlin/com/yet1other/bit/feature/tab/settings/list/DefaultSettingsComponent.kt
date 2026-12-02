package com.yet1other.bit.feature.tab.settings.list

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.router.slot.ChildSlot
import com.arkivanov.decompose.router.slot.SlotNavigation
import com.arkivanov.decompose.router.slot.activate
import com.arkivanov.decompose.router.slot.childSlot
import com.arkivanov.decompose.router.slot.dismiss
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.operator.map
import com.arkivanov.mvikotlin.core.instancekeeper.getStore
import com.yet1other.bit.common.decompose.asValue
import com.yet1other.bit.domain.settings.SettingsRepository
import com.yet1other.bit.domain.settings.ThemeMode
import com.yet1other.bit.feature.tab.settings.dialog.EditNicknameComponent
import com.yet1other.bit.feature.tab.settings.list.SettingsComponent.Dialog
import com.yet1other.bit.feature.tab.settings.list.SettingsComponent.Output
import com.yet1other.bit.feature.tab.settings.list.SettingsComponent.Page
import com.yet1other.bit.feature.tab.settings.list.mapper.toModel
import com.yet1other.bit.feature.tab.settings.list.store.SettingsStore
import com.yet1other.bit.feature.tab.settings.list.store.SettingsStoreFactory
import dev.zacsweers.metro.Inject
import kotlinx.serialization.Serializable

internal class DefaultSettingsComponent(
    componentContext: ComponentContext,
    storeFactory: SettingsStoreFactory,
    private val editNickname: EditNicknameComponent.Factory,
    settings: SettingsRepository,
    private val onOutput: (Output) -> Unit,
) : SettingsComponent, ComponentContext by componentContext {

    private val store = instanceKeeper.getStore { storeFactory.create() }
    private val dialogNavigation = SlotNavigation<DialogConfig>()

    override val model: Value<SettingsComponent.Model> = store.asValue().map { it.toModel(settings.about) }

    override val dialogSlot: Value<ChildSlot<*, Dialog>> = childSlot(
        source = dialogNavigation,
        serializer = DialogConfig.serializer(),
        handleBackButton = true,
        childFactory = ::dialog,
    )

    private fun dialog(config: DialogConfig, context: ComponentContext): Dialog =
        when (config) {
            DialogConfig.MyQrCode -> Dialog.MyQrCode
            is DialogConfig.EditNickname -> Dialog.EditNickname(
                editNickname(context, config.nickname, onFinished = dialogNavigation::dismiss),
            )
            DialogConfig.Theme -> Dialog.Theme
        }

    override fun onFingerprintToggled() = store.accept(SettingsStore.Intent.ToggleFingerprint)

    override fun onMyQrCodeClicked() = dialogNavigation.activate(DialogConfig.MyQrCode)

    override fun onEditClicked() =
        dialogNavigation.activate(DialogConfig.EditNickname(store.state.identity?.nickname.orEmpty()))

    override fun onAppearanceClicked() = dialogNavigation.activate(DialogConfig.Theme)

    override fun onThemeSelected(mode: ThemeMode) {
        store.accept(SettingsStore.Intent.SelectTheme(mode))
        dialogNavigation.dismiss()
    }

    override fun onAboutClicked() = onOutput(Output.OpenPage(Page.About))

    override fun onDialogDismissed() = dialogNavigation.dismiss()

    @Serializable
    private sealed interface DialogConfig {
        @Serializable
        data object MyQrCode : DialogConfig

        /** [nickname]: the text the field starts with. */
        @Serializable
        data class EditNickname(val nickname: String) : DialogConfig

        @Serializable
        data object Theme : DialogConfig
    }
}

@Inject
internal class DefaultSettingsComponentFactory(
    private val storeFactory: SettingsStoreFactory,
    private val editNickname: EditNicknameComponent.Factory,
    private val settings: SettingsRepository,
) : SettingsComponent.Factory {
    override fun invoke(componentContext: ComponentContext, onOutput: (Output) -> Unit): SettingsComponent =
        DefaultSettingsComponent(componentContext, storeFactory, editNickname, settings, onOutput)
}
