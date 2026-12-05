package com.yet1other.bit.feature.tab.chats.sheet.network

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.feature.tab.chats.sheet.network.NetworkSheetComponent.Output
import dev.zacsweers.metro.Inject

/** The parent maps its own store into [model], so the sheet follows the chip while it is open. */
internal class DefaultNetworkSheetComponent(
    componentContext: ComponentContext,
    override val model: Value<NetworkSheetComponent.Model>,
    private val onOutput: (Output) -> Unit,
) : NetworkSheetComponent, ComponentContext by componentContext {

    override fun onNetworkSettingsClicked() = onOutput(Output.OpenNetworkSettings)

    override fun onCloseClicked() = onOutput(Output.Close)
}

@Inject
internal class DefaultNetworkSheetComponentFactory : NetworkSheetComponent.Factory {
    override fun invoke(
        componentContext: ComponentContext,
        model: Value<NetworkSheetComponent.Model>,
        onOutput: (Output) -> Unit,
    ): NetworkSheetComponent = DefaultNetworkSheetComponent(componentContext, model, onOutput)
}
