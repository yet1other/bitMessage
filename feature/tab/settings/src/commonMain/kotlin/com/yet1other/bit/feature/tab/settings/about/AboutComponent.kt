package com.yet1other.bit.feature.tab.settings.about

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value

/** C10 About subpage: the app and protocol versions. */
interface AboutComponent {
    val model: Value<Model>

    fun onBackClicked()

    data class Model(
        val version: String,
        val protocolVersion: Int,
    )

    fun interface Factory {
        operator fun invoke(componentContext: ComponentContext, onBack: () -> Unit): AboutComponent
    }
}
