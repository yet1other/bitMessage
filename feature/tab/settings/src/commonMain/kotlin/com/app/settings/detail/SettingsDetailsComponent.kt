package com.app.settings.detail

import com.app.settings.SettingType
import com.arkivanov.decompose.value.Value
import com.instanotes.domain.model.Language
import com.instanotes.domain.model.Theme
import com.instanotes.domain.model.ThemeTarget

interface SettingsDetailsComponent {
    val model: Value<Model>

    data class Model(
        val theme: Theme,
        val target: ThemeTarget,
        val settingType: SettingType,
        val language: Language
    )

    fun onBackClick()

    fun onThemeChange(theme: Theme)
    fun onTargetChange(target: ThemeTarget)
    fun onLanguageChange(language: Language)

}