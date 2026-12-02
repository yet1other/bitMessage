package com.yet1other.bit.feature.tab.settings.dialog.mapper

import com.yet1other.bit.feature.tab.settings.dialog.EditNicknameComponent
import com.yet1other.bit.feature.tab.settings.dialog.store.EditNicknameStore

internal fun EditNicknameStore.State.toModel() = EditNicknameComponent.Model(text = text, error = error)
