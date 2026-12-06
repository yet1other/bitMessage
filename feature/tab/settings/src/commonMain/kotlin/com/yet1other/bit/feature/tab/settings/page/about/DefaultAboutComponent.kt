package com.yet1other.bit.feature.tab.settings.page.about

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.domain.settings.SettingsRepository
import dev.zacsweers.metro.Inject

/** Fixed values, so no store. */
internal class DefaultAboutComponent(
    componentContext: ComponentContext,
    settings: SettingsRepository,
    private val onBack: () -> Unit,
) : AboutComponent, ComponentContext by componentContext {

    override val model: Value<AboutComponent.Model> = MutableValue(
        AboutComponent.Model(
            version = settings.about.version,
            protocolVersion = settings.about.protocolVersion,
            hasLicenses = false,
            sourceCodeUrl = null,
        ),
    )

    override fun onBackClicked() = onBack()

    override fun onLicensesClicked() = Unit
}

@Inject
internal class DefaultAboutComponentFactory(
    private val settings: SettingsRepository,
) : AboutComponent.Factory {
    override fun invoke(componentContext: ComponentContext, onBack: () -> Unit): AboutComponent =
        DefaultAboutComponent(componentContext, settings, onBack)
}
