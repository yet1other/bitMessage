package com.yet1other.bit.ui.screens.groupchat.page.members

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.yet1other.bit.feature.groupchat.page.members.MembersComponent
import com.yet1other.bit.feature.groupchat.page.members.MembersComponent.Member
import com.yet1other.bit.feature.groupchat.page.members.MembersComponent.Reach
import com.yet1other.bit.feature.groupchat.page.members.MembersComponent.Section
import com.yet1other.bit.feature.groupchat.page.members.MembersComponent.SectionKind
import com.yet1other.bit.feature.groupchat.page.members.PreviewMembersComponent
import com.yet1other.bit.resources.AppTheme
import com.yet1other.bit.resources.AppTokens
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.group_member_created
import com.yet1other.bit.resources.group_member_description
import com.yet1other.bit.resources.group_member_description_verified
import com.yet1other.bit.resources.group_member_nearby
import com.yet1other.bit.resources.group_member_options
import com.yet1other.bit.resources.group_member_seen
import com.yet1other.bit.resources.group_member_via_hops
import com.yet1other.bit.resources.group_members_back
import com.yet1other.bit.resources.group_members_invite
import com.yet1other.bit.resources.group_members_key_body
import com.yet1other.bit.resources.group_members_key_title
import com.yet1other.bit.resources.group_members_rename
import com.yet1other.bit.resources.group_members_summary
import com.yet1other.bit.resources.group_section_in_area
import com.yet1other.bit.resources.group_section_out_of_range
import com.yet1other.bit.resources.group_section_you
import com.yet1other.bit.resources.ic_arrow_back
import com.yet1other.bit.resources.ic_edit
import com.yet1other.bit.resources.ic_lock
import com.yet1other.bit.resources.ic_person_add
import com.yet1other.bit.resources.ic_radar
import com.yet1other.bit.resources.ic_verified
import com.yet1other.bit.ui.common.AvatarBadge
import com.yet1other.bit.ui.common.AvatarSize
import com.yet1other.bit.ui.common.CircleIconButton
import com.yet1other.bit.ui.common.FloatingTitlePill
import com.yet1other.bit.ui.common.FloatingTopBar
import com.yet1other.bit.ui.common.IdentityAvatar
import com.yet1other.bit.ui.common.rememberAppMotion
import com.yet1other.bit.ui.screens.groupchat.page.members.dialog.remove.RemoveMemberDialog
import com.yet1other.bit.ui.screens.groupchat.page.members.dialog.rename.RenameGroupDialog
import com.yet1other.bit.ui.screens.groupchat.page.members.sheet.member.MemberSheet
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The member list of a group (Group.dc.html `members`, Groupmgmt-states): Back ("Back to Camp B") and Rename
 * (only while [MembersComponent.Model.canRename]) float over the page; the hero (96 dp initials, name, "8 of 16
 * members · 4 in area"), the key note, Invite peers in this area (only while canInvite), then the sections You,
 * In this area and Out of range. A member row opens the member sheet; your own row is not a button. The title
 * pill fades in once the hero has scrolled away.
 */
@Composable
internal fun MembersContent(component: MembersComponent, modifier: Modifier = Modifier) {
    val model by component.model.subscribeAsState()
    val sheet by component.sheetSlot.subscribeAsState()
    val dialog by component.dialogSlot.subscribeAsState()
    val motion = rememberAppMotion()
    val density = LocalDensity.current
    val listState = rememberLazyListState()
    val heroGone by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 } }
    var barHeight by remember { mutableIntStateOf(0) }
    val colors = MaterialTheme.colorScheme

    Surface(modifier = modifier.fillMaxSize(), color = colors.surface, contentColor = colors.onSurface) {
        Box(Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = with(density) { barHeight.toDp() }),
            ) {
                item(key = "hero") { MembersHero(model) }
                item(key = "key") { KeyNote() }
                if (model.canInvite) {
                    item(key = "invite") {
                        Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                            FilledTonalButton(onClick = component::onInviteClicked, contentPadding = ButtonDefaults.SmallContentPadding) {
                                Icon(painterResource(Res.drawable.ic_person_add), contentDescription = null, modifier = Modifier.size(ButtonDefaults.SmallIconSize))
                                Text(stringResource(Res.string.group_members_invite), modifier = Modifier.padding(start = ButtonDefaults.IconSpacing))
                            }
                        }
                    }
                }
                model.sections.filter { it.members.isNotEmpty() }.forEach { section ->
                    item(key = "section-${section.kind}") { SectionTitle(section) }
                    items(section.members, key = { it.key.value }) { member ->
                        MemberRow(member = member, onOpen = { component.onMemberClicked(member.key) })
                    }
                }
                item(key = "bottom") {
                    Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)).padding(bottom = 16.dp))
                }
            }
            FloatingTopBar(
                modifier = Modifier.onSizeChanged { barHeight = it.height },
                navigationIcon = {
                    CircleIconButton(
                        painter = painterResource(Res.drawable.ic_arrow_back),
                        contentDescription = stringResource(Res.string.group_members_back, model.name),
                        onClick = component::onBackClicked,
                    )
                },
                actions = {
                    if (model.canRename) {
                        CircleIconButton(
                            painter = painterResource(Res.drawable.ic_edit),
                            contentDescription = stringResource(Res.string.group_members_rename),
                            onClick = component::onRenameClicked,
                        )
                    }
                },
                title = {
                    AnimatedVisibility(visible = heroGone, enter = motion.fadeEnter(), exit = motion.fadeExit()) {
                        FloatingTitlePill(
                            title = model.name,
                            avatar = { IdentityAvatar(initial = model.initials, colorIndex = model.colorIndex, size = AvatarSize.Small) },
                        )
                    }
                },
            )
        }
    }

    sheet.child?.instance?.let { child ->
        when (child) {
            is MembersComponent.Sheet.Member -> MemberSheet(child.component)
        }
    }
    dialog.child?.instance?.let { child ->
        when (child) {
            is MembersComponent.Dialog.Rename -> RenameGroupDialog(child.component)
            is MembersComponent.Dialog.Remove -> RemoveMemberDialog(child.component)
        }
    }
}

@Composable
private fun MembersHero(model: MembersComponent.Model) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        IdentityAvatar(initial = model.initials, colorIndex = model.colorIndex, size = AvatarSize.Hero)
        Text(
            text = model.name,
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Row(
            modifier = Modifier.semantics(mergeDescendants = true) { },
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(Res.drawable.ic_lock), contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(AppTokens.Size.iconMedium))
            Text(
                text = stringResource(Res.string.group_members_summary, model.memberCount, model.maxMembers, model.inArea),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** The key note: surface-container, large corners, lock icon, body-medium and body-small. */
@Composable
private fun KeyNote() {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp)
            .clip(RoundedCornerShape(AppTokens.Corner.large))
            .background(colors.surfaceContainer)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .semantics(mergeDescendants = true) { },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(painterResource(Res.drawable.ic_lock), contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(AppTokens.Size.iconMedium))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(Res.string.group_members_key_title), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            Text(stringResource(Res.string.group_members_key_body), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun SectionTitle(section: Section) {
    val count = section.members.size
    val text = when (section.kind) {
        SectionKind.You -> stringResource(Res.string.group_section_you)
        SectionKind.InArea -> stringResource(Res.string.group_section_in_area, count)
        SectionKind.OutOfRange -> stringResource(Res.string.group_section_out_of_range, count)
    }
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)
            .semantics { heading() },
    )
}

/**
 * A member: 40 dp avatar (radar badge while reachable), name with the verified icon, and the reach line ("Nearby",
 * "Via 2 hops", "Seen 13:05"; yours: "Created the group"). Read as "Ana, verified. Nearby" with "Open options".
 */
@Composable
private fun MemberRow(member: Member, onOpen: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val sub = memberLine(member)
    val description = stringResource(
        if (member.verified) Res.string.group_member_description_verified else Res.string.group_member_description,
        member.name,
        sub.orEmpty(),
    ).removeSuffix(". ")
    val optionsLabel = stringResource(Res.string.group_member_options)
    val reachable = member.reach == Reach.Nearby || member.reach is Reach.ViaHops
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clearAndSetSemantics {
                contentDescription = description
                if (!member.you) {
                    role = Role.Button
                    onClick(label = optionsLabel) {
                        onOpen()
                        true
                    }
                }
            }
            .then(if (member.you) Modifier else Modifier.clickable(onClick = onOpen))
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IdentityAvatar(
            initial = member.initial,
            colorIndex = member.colorIndex,
            size = AvatarSize.Medium,
            badge = if (reachable) {
                { AvatarBadge(painterResource(Res.drawable.ic_radar)) }
            } else {
                null
            },
        )
        Column(Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = member.name,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (member.verified) {
                    Icon(painterResource(Res.drawable.ic_verified), contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(AppTokens.Size.iconMedium))
                }
            }
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
    }
}

/** "Nearby", "Via 2 hops", "Seen 13:05", with "Created the group" for the creator. */
@Composable
private fun memberLine(member: Member): String? {
    val reach = member.reach?.let { memberReachText(it) }
    val created = if (member.creator) stringResource(Res.string.group_member_created) else null
    return listOfNotNull(created, reach).joinToString(" · ").ifEmpty { null }
}

/** The reach line of a member (also the member sheet's). */
@Composable
internal fun memberReachText(reach: Reach): String = when (reach) {
    Reach.Nearby -> stringResource(Res.string.group_member_nearby)
    is Reach.ViaHops -> pluralStringResource(Res.plurals.group_member_via_hops, reach.hops, reach.hops)
    is Reach.Seen -> stringResource(Res.string.group_member_seen, reach.lastSeen)
}

@Preview
@Composable
private fun MembersContentPreview() {
    AppTheme(darkTheme = false) { MembersContent(PreviewMembersComponent()) }
}

@Preview
@Composable
private fun MembersContentDarkPreview() {
    AppTheme(darkTheme = true) { MembersContent(PreviewMembersComponent()) }
}

@Preview
@Composable
private fun MembersContentRenamePreview() {
    AppTheme(darkTheme = false) { MembersContent(PreviewMembersComponent(state = PreviewMembersComponent.State.Rename)) }
}
