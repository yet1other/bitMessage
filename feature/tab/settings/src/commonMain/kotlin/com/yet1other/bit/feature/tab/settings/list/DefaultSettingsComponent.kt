package com.yet1other.bit.feature.tab.settings

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.operator.map
import com.arkivanov.essenty.backhandler.BackCallback
import com.arkivanov.mvikotlin.core.instancekeeper.getStore
import com.yet1other.bit.common.decompose.asValue
import com.yet1other.bit.domain.settings.SettingsRepository
import com.yet1other.bit.domain.settings.ThemeMode
import com.yet1other.bit.feature.tab.settings.SettingsComponent.Dialog
import com.yet1other.bit.feature.tab.settings.SettingsComponent.Page
import com.yet1other.bit.feature.tab.settings.mapper.toModel
import com.yet1other.bit.feature.tab.settings.store.SettingsStore
import com.yet1other.bit.feature.tab.settings.store.SettingsStoreFactory
import dev.zacsweers.metro.Inject

internal class DefaultSettingsComponent(
    componentContext: ComponentContext,
    storeFactory: SettingsStoreFactory,
    settings: SettingsRepository,
    private val onBack: () -> Unit,
) : SettingsComponent, ComponentContext by componentContext {

    private val store = instanceKeeper.getStore { storeFactory.create() }
    private val about = settings.about

    override val model: Value<SettingsComponent.Model> = store.asValue().map { it.toModel(about) }

    /** The About page is inside this component: back leaves it first. */
    private val aboutBack = BackCallback(isEnabled = false) { store.accept(SettingsStore.Intent.Open(Page.Main)) }

    init {
        backHandler.register(aboutBack)
        model.subscribe { aboutBack.isEnabled = it.page == Page.About }
    }

    override fun onFingerprintToggled() = store.accept(SettingsStore.Intent.ToggleFingerprint)
    override fun onMyQrCodeClicked() = store.accept(SettingsStore.Intent.Show(Dialog.MyQrCode))
    override fun onEditClicked() = store.accept(SettingsStore.Intent.Edit)
    override fun onNicknameChanged(text: String) = store.accept(SettingsStore.Intent.ChangeNickname(text))
    override fun onNicknameSaved() = store.accept(SettingsStore.Intent.SaveNickname)
    override fun onAppearanceClicked() = store.accept(SettingsStore.Intent.Show(Dialog.Theme))
    override fun onThemeSelected(mode: ThemeMode) = store.accept(SettingsStore.Intent.SelectTheme(mode))
    override fun onAboutClicked() = store.accept(SettingsStore.Intent.Open(Page.About))
    override fun onDismiss() = store.accept(SettingsStore.Intent.Show(null))

    override fun onBackClicked() {
        if (store.state.page == Page.About) store.accept(SettingsStore.Intent.Open(Page.Main)) else onBack()
    }
}

@Inject
internal class DefaultSettingsComponentFactory(
    private val storeFactory: SettingsStoreFactory,
    private val settings: SettingsRepository,
) : SettingsComponent.Factory {
    override fun invoke(componentContext: ComponentContext, onBack: () -> Unit): SettingsComponent =
        DefaultSettingsComponent(componentContext, storeFactory, settings, onBack)
}
