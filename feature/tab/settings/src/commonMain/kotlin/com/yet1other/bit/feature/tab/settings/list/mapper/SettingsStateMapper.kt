package com.yet1other.bit.feature.tab.settings.list.mapper

import com.yet1other.bit.domain.settings.AboutInfo
import com.yet1other.bit.feature.tab.settings.list.SettingsComponent
import com.yet1other.bit.feature.tab.settings.list.store.SettingsStore

internal fun SettingsStore.State.toModel(about: AboutInfo) = SettingsComponent.Model(
    nickname = identity?.nickname.orEmpty(),
    initial = identity?.nickname?.firstOrNull()?.uppercase() ?: "?",
    colorIndex = identity?.keys?.colorIndex,
    fingerprint = identity?.keys?.fingerprint.orEmpty(),
    fingerprintOpen = fingerprintOpen,
    qrText = identity?.keys?.qrText.orEmpty(),
    theme = theme,
    version = about.version,
)
