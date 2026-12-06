package com.yet1other.bit.feature.groupchat

import com.arkivanov.decompose.Child
import com.arkivanov.decompose.router.slot.ChildSlot

/** A slot for the Preview components: the child is its own configuration (as in `PreviewSettingsComponent`). */
internal fun <T : Any> previewSlot(instance: T?): ChildSlot<Any, T> =
    ChildSlot(instance?.let { Child.Created(configuration = it, instance = it) })
