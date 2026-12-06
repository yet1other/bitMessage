package com.yet1other.bit.feature.groupchat.page.members.sheet.member

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.feature.groupchat.MemberKey
import com.yet1other.bit.feature.groupchat.page.members.MembersComponent
import com.yet1other.bit.feature.groupchat.page.members.sheet.member.MemberSheetComponent.Action
import com.yet1other.bit.feature.groupchat.page.members.sheet.member.MemberSheetComponent.Output

/** For Compose previews and UI tests. The default is the drawn frame: Giorgi, via 2 hops, not verified. */
class PreviewMemberSheetComponent(
    model: MemberSheetComponent.Model = MemberSheetComponent.Model(
        member = MemberKey("giorgi"),
        name = "Giorgi",
        initial = "G",
        colorIndex = 7,
        verified = false,
        reach = MembersComponent.Reach.ViaHops(2),
        actions = Action.entries,
    ),
    private val onOutput: (Output) -> Unit = {},
) : MemberSheetComponent {
    override val model: Value<MemberSheetComponent.Model> = MutableValue(model)

    override fun onActionClicked(action: Action) = onOutput(Output.Picked(model.value.member, action))

    override fun onDismissed() = onOutput(Output.Dismissed)
}
