package com.app.settings.list

import com.app.settings.SettingType
import com.arkivanov.decompose.value.Value

interface SettingsComponent {
    val model: Value<Model>

    data class Model(
        val selectedSetting: SettingType?,
    )

    fun onGeneralClick()
    fun onNotificationClick()
    fun onStorageClick()
    fun onAppearanceClick()
    fun onLanguageClick()

}