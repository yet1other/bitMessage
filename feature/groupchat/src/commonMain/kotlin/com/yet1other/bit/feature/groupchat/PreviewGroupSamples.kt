package com.yet1other.bit.feature.groupchat

import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.feature.groupchat.page.members.MembersComponent
import com.yet1other.bit.feature.groupchat.page.members.MembersComponent.Member
import com.yet1other.bit.feature.groupchat.page.members.MembersComponent.Reach

/** The design's Camp B: 8 of 16 members, 4 in the area (Group.dc.html). Sample data for the Preview components. */
internal object PreviewGroupSamples {
    const val NAME = "Camp B"
    const val INITIALS = "CB"
    const val COLOR = 6

    val you = member("you", "You", 4, Reach.Nearby, verified = false, you = true)
    val ana = member("ana", "Ana", 1, Reach.Nearby, verified = true)
    val giorgi = member("giorgi", "Giorgi", 7, Reach.ViaHops(2), verified = false)
    val nino = member("nino", "Nino", 3, Reach.Nearby, verified = true)
    val sam = member("sam", "Sam K.", 5, Reach.ViaHops(3), verified = true)
    val levan = member("levan", "Levan", 2, Reach.Seen("13:05"), verified = false)
    val mariam = member("mariam", "Mariam Beridze", 0, Reach.Seen("12:50"), verified = false)
    val dato = member("dato", "Dato", 6, Reach.Seen("Mon"), verified = false)

    val members: List<Member> = listOf(you, ana, giorgi, nino, sam, levan, mariam, dato)

    /** Each member's private chat, for Message privately / View profile. */
    fun chatOf(member: MemberKey): ChatId = ChatId(100L + members.indexOfFirst { it.key == member })

    /** The member list sections; empty sections are left out. */
    fun sections(members: List<Member>): List<MembersComponent.Section> = listOf(
        MembersComponent.Section(MembersComponent.SectionKind.You, members.filter { it.you }),
        MembersComponent.Section(MembersComponent.SectionKind.InArea, members.filter { !it.you && it.reach !is Reach.Seen }),
        MembersComponent.Section(MembersComponent.SectionKind.OutOfRange, members.filter { !it.you && it.reach is Reach.Seen }),
    ).filter { it.members.isNotEmpty() }

    fun inArea(members: List<Member>): Int = members.count { !it.you && it.reach !is Reach.Seen }

    private fun member(key: String, name: String, color: Int, reach: Reach, verified: Boolean, you: Boolean = false) =
        Member(
            key = MemberKey(key),
            name = name,
            initial = name.take(1),
            colorIndex = color,
            you = you,
            creator = you,
            verified = verified,
            reach = if (you) null else reach,
        )
}
