package com.app.settings.detail

import com.app.settings.SettingType
import com.app.settings.detail.SettingsDetailsComponent.Model
import com.app.settings.detail.store.SettingsDetailStore
import com.app.settings.detail.store.SettingsDetailStoreFactory
import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.operator.map
import com.arkivanov.mvikotlin.core.instancekeeper.getStore
import com.instanotes.common.decompose.asValue
import com.instanotes.domain.model.Language
import com.instanotes.domain.model.Theme
import com.instanotes.domain.model.ThemeTarget

class DefaultSettingsDetailsComponent(
    componentContext: ComponentContext,
    settingType: SettingType,
    private val onBacked: () -> Unit,
) : ComponentContext by componentContext, SettingsDetailsComponent {

    private val storeFactory = SettingsDetailStoreFactory()

    private val store = instanceKeeper.getStore { storeFactory.create() }

    override val model: Value<Model> = store.asValue().map {
        Model(
            theme = it.theme,
            target = it.target,
            settingType = settingType,
            language = it.language
        )
    }

    override fun onBackClick() = onBacked()

    override fun onThemeChange(theme: Theme) {
        store.accept(SettingsDetailStore.Intent.ChangeTheme(theme))
    }

    override fun onTargetChange(target: ThemeTarget) {
        store.accept(SettingsDetailStore.Intent.ChangeTarget(target))
    }

    override fun onLanguageChange(language: Language) {
        store.accept(SettingsDetailStore.Intent.ChangeLanguage(language))
    }
}