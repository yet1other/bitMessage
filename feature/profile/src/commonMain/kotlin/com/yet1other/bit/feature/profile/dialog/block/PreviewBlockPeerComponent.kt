package com.yet1other.bit.feature.profile.dialog.block

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.feature.profile.dialog.block.BlockPeerComponent.Output

/** For Compose previews and UI tests. */
class PreviewBlockPeerComponent(
    nickname: String? = "Sam",
    code: String = "7C41",
    private val onOutput: (Output) -> Unit = {},
) : BlockPeerComponent {

    override val model: Value<BlockPeerComponent.Model> = MutableValue(BlockPeerComponent.Model(nickname, code))

    override fun onBlockClicked() = onOutput(Output.Blocked)

    override fun onCancelClicked() = onOutput(Output.Cancelled)
}
