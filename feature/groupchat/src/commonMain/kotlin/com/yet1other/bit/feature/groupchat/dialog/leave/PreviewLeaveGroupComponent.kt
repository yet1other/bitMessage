package com.yet1other.bit.feature.groupchat.dialog.leave

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.feature.groupchat.dialog.leave.LeaveGroupComponent.Output

/** For Compose previews and UI tests. */
class PreviewLeaveGroupComponent(
    groupName: String = "Camp B",
    private val onOutput: (Output) -> Unit = {},
) : LeaveGroupComponent {
    override val model: Value<LeaveGroupComponent.Model> = MutableValue(LeaveGroupComponent.Model(groupName))

    override fun onLeaveClicked() = onOutput(Output.Confirmed)

    override fun onCancelClicked() = onOutput(Output.Cancelled)
}
