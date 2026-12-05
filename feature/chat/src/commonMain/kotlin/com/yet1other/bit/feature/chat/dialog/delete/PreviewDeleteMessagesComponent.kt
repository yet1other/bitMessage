package com.yet1other.bit.feature.chat.dialog.delete

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.feature.chat.PeerName
import com.yet1other.bit.feature.chat.dialog.delete.DeleteMessagesComponent.Output

/** For Compose previews and UI tests: [count] 1 or 2 as in the design. */
class PreviewDeleteMessagesComponent(
    count: Int = 2,
    peer: PeerName = PeerName("Sam", "7C41"),
    private val onOutput: (Output) -> Unit = {},
) : DeleteMessagesComponent {

    override val model: Value<DeleteMessagesComponent.Model> = MutableValue(DeleteMessagesComponent.Model(count, peer))

    override fun onDeleteClicked() = onOutput(Output.Deleted)

    override fun onCancelClicked() = onOutput(Output.Cancelled)
}
