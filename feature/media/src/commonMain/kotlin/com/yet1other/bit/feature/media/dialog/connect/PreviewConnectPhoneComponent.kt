package com.yet1other.bit.feature.media.dialog.connect

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.feature.media.dialog.connect.ConnectPhoneComponent.Output

/** For Compose previews and UI tests. */
class PreviewConnectPhoneComponent(
    peerName: String = "Sam",
    private val onOutput: (Output) -> Unit = {},
) : ConnectPhoneComponent {
    override val model: Value<ConnectPhoneComponent.Model> = MutableValue(ConnectPhoneComponent.Model(peerName))

    override fun onContinueClicked() = onOutput(Output.Confirmed)

    override fun onCancelClicked() = onOutput(Output.Cancelled)
}
