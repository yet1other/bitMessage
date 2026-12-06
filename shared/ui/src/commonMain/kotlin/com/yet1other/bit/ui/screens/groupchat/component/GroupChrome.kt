package com.yet1other.bit.ui.screens.groupchat.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yet1other.bit.feature.groupchat.GroupComponent.Banner
import com.yet1other.bit.feature.groupchat.GroupComponent.Model
import com.yet1other.bit.resources.AppTokens
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.common_more_options
import com.yet1other.bit.resources.group_back
import com.yet1other.bit.resources.group_banner_most_away_body
import com.yet1other.bit.resources.group_banner_most_away_title
import com.yet1other.bit.resources.group_banner_out_body
import com.yet1other.bit.resources.group_banner_out_title
import com.yet1other.bit.resources.group_member_count
import com.yet1other.bit.resources.group_menu_archive
import com.yet1other.bit.resources.group_menu_mute
import com.yet1other.bit.resources.group_menu_unmute
import com.yet1other.bit.resources.group_pill_action
import com.yet1other.bit.resources.group_pill_description
import com.yet1other.bit.resources.group_pill_description_muted
import com.yet1other.bit.resources.ic_archive
import com.yet1other.bit.resources.ic_arrow_back
import com.yet1other.bit.resources.ic_group
import com.yet1other.bit.resources.ic_link_off
import com.yet1other.bit.resources.ic_lock
import com.yet1other.bit.resources.ic_more_vert
import com.yet1other.bit.resources.ic_notifications_active
import com.yet1other.bit.resources.ic_notifications_off
import com.yet1other.bit.ui.common.AvatarSize
import com.yet1other.bit.ui.common.CircleIconButton
import com.yet1other.bit.ui.common.FloatingTitlePill
import com.yet1other.bit.ui.common.FloatingTitlePillDefaults
import com.yet1other.bit.ui.common.FloatingTopBar
import com.yet1other.bit.ui.common.IdentityAvatar
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The group's floating top bar: Back ("Back to chats"), the title pill (initials, name, group and mute icons,
 * "lock 8 members · radar 4 in area"; one reach icon at the largest text sizes), read as "Camp B, private group,
 * 8 members, muted, 4 in area" with "Open members", and More options with the group menu ([menu]) anchored to it.
 */
@Composable
internal fun GroupTopBar(
    model: Model,
    onBackClicked: () -> Unit,
    onHeaderClicked: () -> Unit,
    onMenuClicked: () -> Unit,
    modifier: Modifier = Modifier,
    menu: @Composable () -> Unit = {},
) {
    val members = pluralStringResource(Res.plurals.group_member_count, model.memberCount, model.memberCount)
    val reach = groupReachText(model.reach)
    val reachIcon = painterResource(groupReachIcon(model.reach))
    val description = stringResource(
        if (model.muted) Res.string.group_pill_description_muted else Res.string.group_pill_description,
        model.name,
        members,
        reach,
    )
    FloatingTopBar(
        modifier = modifier,
        navigationIcon = {
            CircleIconButton(
                painter = painterResource(Res.drawable.ic_arrow_back),
                contentDescription = stringResource(Res.string.group_back),
                onClick = onBackClicked,
            )
        },
        actions = {
            Box {
                CircleIconButton(
                    painter = painterResource(Res.drawable.ic_more_vert),
                    contentDescription = stringResource(Res.string.common_more_options),
                    onClick = onMenuClicked,
                )
                menu()
            }
        },
        title = {
            FloatingTitlePill(
                title = model.name,
                onClick = onHeaderClicked,
                onClickLabel = stringResource(Res.string.group_pill_action),
                contentDescription = description,
                avatar = { IdentityAvatar(initial = model.initials, colorIndex = model.colorIndex, size = AvatarSize.Small) },
                titleIcons = {
                    FloatingTitlePillDefaults.TitleIcon(painterResource(Res.drawable.ic_group))
                    if (model.muted) FloatingTitlePillDefaults.TitleIcon(painterResource(Res.drawable.ic_notifications_off))
                },
                status = {
                    FloatingTitlePillDefaults.StatusIcon(painterResource(Res.drawable.ic_lock))
                    FloatingTitlePillDefaults.StatusText(members)
                    FloatingTitlePillDefaults.Separator()
                    FloatingTitlePillDefaults.StatusIcon(reachIcon)
                    FloatingTitlePillDefaults.StatusText(reach)
                },
                compactStatus = { FloatingTitlePillDefaults.StatusIcon(reachIcon) },
            )
        },
    )
}

/**
 * The banner under the top bar (filled card, link_off): most members out of range, or the whole group out of
 * range with Archive and Mute (Unmute once muted). Screen readers hear it when it appears.
 */
@Composable
internal fun GroupBanner(
    banner: Banner,
    muted: Boolean,
    onArchiveClicked: () -> Unit,
    onMuteClicked: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val (title, body) = when (banner) {
        is Banner.MostAway -> stringResource(Res.string.group_banner_most_away_title) to
            stringResource(Res.string.group_banner_most_away_body, banner.away, banner.others)
        is Banner.OutOfRange -> stringResource(Res.string.group_banner_out_title) to
            pluralStringResource(Res.plurals.group_banner_out_body, banner.historyDays, banner.historyDays)
    }
    Card(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                painter = painterResource(Res.drawable.ic_link_off),
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(AppTokens.Size.icon),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Column(
                    modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(title, style = MaterialTheme.typography.titleSmall)
                    Text(body, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
                if (banner is Banner.OutOfRange) {
                    FlowRow(
                        modifier = Modifier.padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilledTonalButton(onClick = onArchiveClicked, contentPadding = ButtonDefaults.SmallContentPadding) {
                            Icon(painterResource(Res.drawable.ic_archive), contentDescription = null, modifier = Modifier.size(ButtonDefaults.SmallIconSize))
                            Text(stringResource(Res.string.group_menu_archive), modifier = Modifier.padding(start = ButtonDefaults.IconSpacing))
                        }
                        TextButton(onClick = onMuteClicked, contentPadding = ButtonDefaults.SmallContentPadding) {
                            Icon(
                                painter = painterResource(if (muted) Res.drawable.ic_notifications_active else Res.drawable.ic_notifications_off),
                                contentDescription = null,
                                modifier = Modifier.size(ButtonDefaults.SmallIconSize),
                            )
                            Text(
                                text = stringResource(if (muted) Res.string.group_menu_unmute else Res.string.group_menu_mute),
                                modifier = Modifier.padding(start = ButtonDefaults.IconSpacing),
                            )
                        }
                    }
                }
            }
        }
    }
}
