package com.yet1other.bit.ui.screens.groupchat.menu.group

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.yet1other.bit.feature.groupchat.menu.group.GroupMenuComponent
import com.yet1other.bit.feature.groupchat.menu.group.GroupMenuComponent.Item
import com.yet1other.bit.resources.AppTokens
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.common_more_options
import com.yet1other.bit.resources.group_menu_archive
import com.yet1other.bit.resources.group_menu_leave
import com.yet1other.bit.resources.group_menu_members
import com.yet1other.bit.resources.group_menu_mute
import com.yet1other.bit.resources.group_menu_unmute
import com.yet1other.bit.resources.ic_archive
import com.yet1other.bit.resources.ic_group
import com.yet1other.bit.resources.ic_logout
import com.yet1other.bit.resources.ic_notifications_active
import com.yet1other.bit.resources.ic_notifications_off
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * The group menu (More options): Members, Mute or Unmute, Archive, Leave group (error colour). A dropdown
 * anchored to the More options button (put it in the button's Box); extra-small corners, surface-container-high,
 * level 2, 48 dp rows with 24 dp on-surface-variant icons. The M3 menu scales in from the anchor (a fade under
 * reduce motion, through the theme's motion scheme).
 */
@Composable
internal fun GroupMenu(component: GroupMenuComponent) {
    val model by component.model.subscribeAsState()
    val colors = MaterialTheme.colorScheme
    val title = stringResource(Res.string.common_more_options)
    DropdownMenu(
        expanded = true,
        onDismissRequest = component::onDismissed,
        modifier = Modifier.widthIn(min = 200.dp).semantics { paneTitle = title },
        shape = RoundedCornerShape(AppTokens.Corner.extraSmall),
        containerColor = colors.surfaceContainerHigh,
        shadowElevation = AppTokens.Elevation.level2,
    ) {
        model.items.forEach { item ->
            val leave = item == Item.Leave
            DropdownMenuItem(
                text = { Text(stringResource(item.label), style = MaterialTheme.typography.bodyLarge) },
                onClick = { component.onItemClicked(item) },
                leadingIcon = {
                    Icon(painterResource(item.icon), contentDescription = null, modifier = Modifier.size(AppTokens.Size.icon))
                },
                colors = if (leave) {
                    MenuDefaults.itemColors(textColor = colors.error, leadingIconColor = colors.error)
                } else {
                    MenuDefaults.itemColors(textColor = colors.onSurface, leadingIconColor = colors.onSurfaceVariant)
                },
                contentPadding = PaddingValues(horizontal = 12.dp),
            )
        }
    }
}

private val Item.label: StringResource
    get() = when (this) {
        Item.Members -> Res.string.group_menu_members
        Item.Mute -> Res.string.group_menu_mute
        Item.Unmute -> Res.string.group_menu_unmute
        Item.Archive -> Res.string.group_menu_archive
        Item.Leave -> Res.string.group_menu_leave
    }

private val Item.icon: DrawableResource
    get() = when (this) {
        Item.Members -> Res.drawable.ic_group
        Item.Mute -> Res.drawable.ic_notifications_off
        Item.Unmute -> Res.drawable.ic_notifications_active
        Item.Archive -> Res.drawable.ic_archive
        Item.Leave -> Res.drawable.ic_logout
    }
