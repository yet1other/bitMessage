package com.yet1other.bit.feature.tab.settings.mapper

import com.yet1other.bit.domain.settings.AboutInfo
import com.yet1other.bit.feature.tab.settings.SettingsComponent
import com.yet1other.bit.feature.tab.settings.store.SettingsStore

internal fun SettingsStore.State.toModel(about: AboutInfo) = SettingsComponent.Model(
    page = page,
    nickname = identity?.nickname.orEmpty(),
    initial = identity?.nickname?.firstOrNull()?.uppercase() ?: "?",
    colorIndex = identity?.keys?.colorIndex,
    fingerprint = identity?.keys?.fingerprint.orEmpty(),
    fingerprintOpen = fingerprintOpen,
    qrText = identity?.keys?.qrText.orEmpty(),
    theme = theme,
    version = about.version,
    protocolVersion = about.protocolVersion,
    dialog = dialog,
)
