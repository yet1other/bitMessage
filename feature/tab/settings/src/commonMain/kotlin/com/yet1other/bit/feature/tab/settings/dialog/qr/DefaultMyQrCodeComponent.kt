package com.yet1other.bit.feature.tab.settings.dialog.qr

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import dev.zacsweers.metro.Inject

internal class DefaultMyQrCodeComponent(
    componentContext: ComponentContext,
    override val model: Value<MyQrCodeComponent.Model>,
    private val onClose: () -> Unit,
) : MyQrCodeComponent, ComponentContext by componentContext {

    override fun onCloseClicked() = onClose()
}

@Inject
internal class DefaultMyQrCodeComponentFactory : MyQrCodeComponent.Factory {
    override fun invoke(
        componentContext: ComponentContext,
        model: Value<MyQrCodeComponent.Model>,
        onClose: () -> Unit,
    ): MyQrCodeComponent = DefaultMyQrCodeComponent(componentContext, model, onClose)
}
