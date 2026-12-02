package com.yet1other.bit.feature.tab.settings.about

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value

/** For Compose previews and UI tests. */
class PreviewAboutComponent : AboutComponent {
    override val model: Value<AboutComponent.Model> = MutableValue(AboutComponent.Model("1.0", 1))
    override fun onBackClicked() = Unit
}
