package com.yet1other.bit.feature.home.mapper

import com.yet1other.bit.domain.note.NoteText
import com.yet1other.bit.feature.home.HomeComponent
import com.yet1other.bit.feature.home.store.HomeStore

internal fun HomeStore.State.toModel() = HomeComponent.Model(
    notes = notes,
    text = text,
    canAdd = NoteText.normalize(text) != null,
)
