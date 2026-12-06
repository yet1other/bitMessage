package com.yet1other.bit.feature.groupchat.page.members

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.router.slot.ChildSlot
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.feature.groupchat.MemberKey
import com.yet1other.bit.feature.groupchat.page.members.dialog.remove.RemoveMemberComponent
import com.yet1other.bit.feature.groupchat.page.members.dialog.rename.RenameGroupComponent
import com.yet1other.bit.feature.groupchat.page.members.sheet.member.MemberSheetComponent

/**
 * C4 member list and group management (Group "members", Groupmgmt-states): top bar with Back and Rename (edit);
 * large header (avatar, name, "8 of 16 members · 4 in area"); the key text ("Messages are end-to-end encrypted.
 * Only group members have the key. A removed member loses access after the key changes. Other members get the
 * new key when they meet."); "Invite peers in this area"; sections You, "In this area · 4", "Out of range · 3".
 * Tapping a member opens the actions sheet ([sheetSlot]); Rename and Remove are dialogs ([dialogSlot]).
 * The title pill is hidden while the large header is on screen (Motion-profile, bars note).
 *
 * No Default yet: **M6**. It needs the signed roster with each member's nickname, colour and trust (Verified, M5),
 * reachability per member from `PeerDirectory` (Nearby, via N hops, last seen), the creator flag (only the creator
 * changes the roster: remove makes a new epoch, ADR-012), `GroupRepository.rename` (48 B) and `removeMember`, and
 * a way to the member's private chat (`ChatId`) for Message privately / View profile.
 */
interface MembersComponent {
    val model: Value<Model>

    /** The member actions sheet. */
    val sheetSlot: Value<ChildSlot<*, Sheet>>

    /** Rename or Remove. */
    val dialogSlot: Value<ChildSlot<*, Dialog>>

    /** Back to the group chat. */
    fun onBackClicked()

    /** The edit button in the top bar; only while [Model.canRename]. */
    fun onRenameClicked()

    /** Only while [Model.canInvite]. */
    fun onInviteClicked()

    /** A member row (not your own): the actions sheet. */
    fun onMemberClicked(member: MemberKey)

    data class Model(
        val name: String,
        val initials: String,
        val colorIndex: Int,
        /** "8 of 16 members". */
        val memberCount: Int,
        val maxMembers: Int,
        /** "4 in area": other members reachable now. */
        val inArea: Int,
        /** You, In this area, Out of range; an empty section is left out. */
        val sections: List<Section>,
        val canRename: Boolean,
        /** Invite peers in this area: false when the group is full (16) or you cannot add members. */
        val canInvite: Boolean,
    )

    /** Section titles: "You", "In this area · N", "Out of range · N" (N = [members] size). */
    data class Section(
        val kind: SectionKind,
        val members: List<Member>,
    )

    enum class SectionKind { You, InArea, OutOfRange }

    /**
     * A member row: avatar (radar badge while reachable), name, verified icon, and a second line: [reach] for
     * others ("Nearby", "Via 2 hops", "Seen 13:05"); "Created the group" for you when [creator].
     */
    data class Member(
        val key: MemberKey,
        val name: String,
        val initial: String,
        val colorIndex: Int,
        val you: Boolean,
        val creator: Boolean,
        val verified: Boolean,
        /** Null for you. */
        val reach: Reach?,
    )

    sealed interface Reach {
        /** "Nearby" (1 hop). */
        data object Nearby : Reach

        /** "Via 2 hops". */
        data class ViaHops(val hops: Int) : Reach

        /** Out of range, "Seen 13:05" / "Seen Mon": [lastSeen] is formatted by the mapper. */
        data class Seen(val lastSeen: String) : Reach
    }

    sealed interface Sheet {
        class Member(val component: MemberSheetComponent) : Sheet
    }

    sealed interface Dialog {
        class Rename(val component: RenameGroupComponent) : Dialog

        class Remove(val component: RemoveMemberComponent) : Dialog
    }

    sealed interface Output {
        data object Back : Output

        data class OpenChat(val chat: ChatId) : Output

        data class OpenProfile(val chat: ChatId) : Output

        data object InvitePeers : Output
    }

    fun interface Factory {
        operator fun invoke(
            componentContext: ComponentContext,
            group: ChatId,
            onOutput: (Output) -> Unit,
        ): MembersComponent
    }
}
