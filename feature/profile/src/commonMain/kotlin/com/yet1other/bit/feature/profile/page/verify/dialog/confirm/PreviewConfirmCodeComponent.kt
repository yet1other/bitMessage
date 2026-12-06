package com.yet1other.bit.feature.profile.page.verify.dialog.confirm

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.feature.profile.page.verify.PreviewVerifyComponent
import com.yet1other.bit.feature.profile.page.verify.VerifyComponent
import com.yet1other.bit.feature.profile.page.verify.dialog.confirm.ConfirmCodeComponent.Output

/** For Compose previews and UI tests: Sam scanned your code; [peer] Ruslan is the frame on Sam's phone. */
class PreviewConfirmCodeComponent(
    peer: VerifyComponent.Peer = PreviewVerifyComponent.SAM,
    private val onOutput: (Output) -> Unit = {},
) : ConfirmCodeComponent {

    override val model: Value<ConfirmCodeComponent.Model> =
        MutableValue(ConfirmCodeComponent.Model(peer, PreviewVerifyComponent.CHECK_CODE))

    override fun onMatchClicked() = onOutput(Output.Matched)

    override fun onDifferentClicked() = onOutput(Output.Different)
}
