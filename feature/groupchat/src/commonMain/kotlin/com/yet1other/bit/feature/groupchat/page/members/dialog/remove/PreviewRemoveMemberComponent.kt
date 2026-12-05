package com.yet1other.bit.feature.groupchat.page.members.dialog.remove

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.feature.groupchat.MemberKey
import com.yet1other.bit.feature.groupchat.page.members.dialog.remove.RemoveMemberComponent.Output

/** For Compose previews and UI tests. */
class PreviewRemoveMemberComponent(
    private val member: MemberKey = MemberKey("giorgi"),
    memberName: String = "Giorgi",
    groupName: String = "Camp B",
    private val onOutput: (Output) -> Unit = {},
) : RemoveMemberComponent {
    override val model: Value<RemoveMemberComponent.Model> =
        MutableValue(RemoveMemberComponent.Model(memberName, groupName))

    override fun onRemoveClicked() = onOutput(Output.Confirmed(member))

    override fun onCancelClicked() = onOutput(Output.Cancelled)
}
