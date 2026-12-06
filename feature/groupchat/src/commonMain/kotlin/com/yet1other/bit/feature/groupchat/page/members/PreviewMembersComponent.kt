package com.yet1other.bit.feature.groupchat.page.members

import com.arkivanov.decompose.router.slot.ChildSlot
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.feature.groupchat.GroupLimits
import com.yet1other.bit.feature.groupchat.MemberKey
import com.yet1other.bit.feature.groupchat.PreviewGroupSamples
import com.yet1other.bit.feature.groupchat.page.members.MembersComponent.Dialog
import com.yet1other.bit.feature.groupchat.page.members.MembersComponent.Output
import com.yet1other.bit.feature.groupchat.page.members.MembersComponent.Sheet
import com.yet1other.bit.feature.groupchat.page.members.dialog.remove.PreviewRemoveMemberComponent
import com.yet1other.bit.feature.groupchat.page.members.dialog.remove.RemoveMemberComponent
import com.yet1other.bit.feature.groupchat.page.members.dialog.rename.PreviewRenameGroupComponent
import com.yet1other.bit.feature.groupchat.page.members.dialog.rename.RenameGroupComponent
import com.yet1other.bit.feature.groupchat.page.members.sheet.member.MemberSheetComponent
import com.yet1other.bit.feature.groupchat.page.members.sheet.member.PreviewMemberSheetComponent
import com.yet1other.bit.feature.groupchat.previewSlot

/**
 * For Compose previews and UI tests: Camp B, you are the creator. [state] picks the Groupmgmt-states frame;
 * every intent works (sheet, rename with the 48-byte stop, remove). [onRenamed] lets a preview parent follow a
 * rename.
 */
class PreviewMembersComponent(
    state: State = State.Members,
    name: String = PreviewGroupSamples.NAME,
    private val onRenamed: (String) -> Unit = {},
    private val onOutput: (Output) -> Unit = {},
) : MembersComponent {

    /** The drawn frames: "Members: rename in the bar", "Rename: 48 B, counter", "Tap a member", "Remove". */
    enum class State { Members, Rename, MemberSheet, RemoveMember }

    private var members = PreviewGroupSamples.members
    private val current = MutableValue(modelOf(name))
    override val model: Value<MembersComponent.Model> = current

    private val sheets = MutableValue<ChildSlot<Any, Sheet>>(ChildSlot())
    override val sheetSlot: Value<ChildSlot<*, Sheet>> = sheets

    private val dialogs = MutableValue<ChildSlot<Any, Dialog>>(ChildSlot())
    override val dialogSlot: Value<ChildSlot<*, Dialog>> = dialogs

    init {
        when (state) {
            State.Members -> Unit
            State.Rename -> openRename(text = "Camp B east")
            State.MemberSheet -> onMemberClicked(PreviewGroupSamples.giorgi.key)
            State.RemoveMember -> openRemove(PreviewGroupSamples.giorgi.key)
        }
    }

    override fun onBackClicked() = onOutput(Output.Back)

    override fun onRenameClicked() = openRename(text = current.value.name)

    override fun onInviteClicked() = onOutput(Output.InvitePeers)

    override fun onMemberClicked(member: MemberKey) {
        val row = members.firstOrNull { it.key == member && !it.you } ?: return
        val reach = row.reach ?: return
        sheets.value = previewSlot(
            Sheet.Member(
                PreviewMemberSheetComponent(
                    model = MemberSheetComponent.Model(
                        member = row.key,
                        name = row.name,
                        initial = row.initial,
                        colorIndex = row.colorIndex,
                        verified = row.verified,
                        reach = reach,
                        actions = MemberSheetComponent.Action.entries,
                    ),
                    onOutput = ::onSheetOutput,
                ),
            ),
        )
    }

    private fun onSheetOutput(output: MemberSheetComponent.Output) {
        sheets.value = ChildSlot()
        when (output) {
            is MemberSheetComponent.Output.Picked -> when (output.action) {
                MemberSheetComponent.Action.MessagePrivately ->
                    onOutput(Output.OpenChat(PreviewGroupSamples.chatOf(output.member)))
                MemberSheetComponent.Action.ViewProfile ->
                    onOutput(Output.OpenProfile(PreviewGroupSamples.chatOf(output.member)))
                MemberSheetComponent.Action.Remove -> openRemove(output.member)
            }
            MemberSheetComponent.Output.Dismissed -> Unit
        }
    }

    private fun openRename(text: String) {
        dialogs.value = previewSlot(
            Dialog.Rename(PreviewRenameGroupComponent(current = current.value.name, text = text, onOutput = ::onRenameOutput)),
        )
    }

    private fun onRenameOutput(output: RenameGroupComponent.Output) {
        dialogs.value = ChildSlot()
        if (output is RenameGroupComponent.Output.Saved) {
            current.value = modelOf(output.name)
            onRenamed(output.name)
        }
    }

    private fun openRemove(member: MemberKey) {
        val row = members.firstOrNull { it.key == member } ?: return
        dialogs.value = previewSlot(
            Dialog.Remove(
                PreviewRemoveMemberComponent(
                    member = member,
                    memberName = row.name,
                    groupName = current.value.name,
                    onOutput = ::onRemoveOutput,
                ),
            ),
        )
    }

    private fun onRemoveOutput(output: RemoveMemberComponent.Output) {
        dialogs.value = ChildSlot()
        if (output is RemoveMemberComponent.Output.Confirmed) {
            members = members.filterNot { it.key == output.member }
            current.value = modelOf(current.value.name)
        }
    }

    private fun modelOf(name: String) = MembersComponent.Model(
        name = name,
        initials = PreviewGroupSamples.INITIALS,
        colorIndex = PreviewGroupSamples.COLOR,
        memberCount = members.size,
        maxMembers = GroupLimits.MAX_MEMBERS,
        inArea = PreviewGroupSamples.inArea(members),
        sections = PreviewGroupSamples.sections(members),
        canRename = true,
        canInvite = members.size < GroupLimits.MAX_MEMBERS,
    )
}
