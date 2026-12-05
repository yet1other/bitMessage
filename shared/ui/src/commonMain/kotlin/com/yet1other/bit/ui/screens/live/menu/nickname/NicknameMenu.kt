package com.yet1other.bit.ui.screens.live.menu.nickname

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import com.yet1other.bit.feature.live.menu.nickname.NicknameMenuComponent
import com.yet1other.bit.feature.live.menu.nickname.NicknameMenuComponent.Action
import com.yet1other.bit.resources.AppTokens
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.ic_block
import com.yet1other.bit.resources.ic_lock
import com.yet1other.bit.resources.ic_person
import com.yet1other.bit.resources.live_action_block
import com.yet1other.bit.resources.live_action_message_privately
import com.yet1other.bit.resources.live_action_view_profile
import com.yet1other.bit.resources.live_nickname_with_suffix
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * The nickname menu ("Tap nickname: message privately", Live-states): a 232 dp dropdown anchored at the tapped
 * nickname (put it in the nickname's Box), titled "Alex #B71C" for screen readers, with Message privately (lock),
 * View profile (person) and Block (block). Extra-small corners, surface-container-high, level 2; the M3 menu
 * scales in from the anchor (a fade under reduce motion, through the theme's motion scheme).
 */
@Composable
internal fun NicknameMenu(component: NicknameMenuComponent) {
    val model by component.model.subscribeAsState()
    val colors = MaterialTheme.colorScheme
    val suffix = model.fingerprintSuffix
    val title = if (suffix != null) {
        stringResource(Res.string.live_nickname_with_suffix, model.nickname, suffix)
    } else {
        model.nickname
    }
    DropdownMenu(
        expanded = true,
        onDismissRequest = component::onDismissed,
        modifier = Modifier.width(232.dp).semantics { paneTitle = title },
        shape = RoundedCornerShape(AppTokens.Corner.extraSmall),
        containerColor = colors.surfaceContainerHigh,
        shadowElevation = AppTokens.Elevation.level2,
    ) {
        model.actions.forEach { action ->
            DropdownMenuItem(
                text = { Text(stringResource(action.label), style = MaterialTheme.typography.bodyLarge) },
                onClick = { component.onActionClicked(action) },
                leadingIcon = {
                    Icon(painterResource(action.icon), contentDescription = null, modifier = Modifier.size(AppTokens.Size.icon))
                },
                colors = MenuDefaults.itemColors(textColor = colors.onSurface, leadingIconColor = colors.onSurfaceVariant),
                contentPadding = PaddingValues(horizontal = 12.dp),
            )
        }
    }
}

private val Action.label: StringResource
    get() = when (this) {
        Action.MessagePrivately -> Res.string.live_action_message_privately
        Action.ViewProfile -> Res.string.live_action_view_profile
        Action.Block -> Res.string.live_action_block
    }

private val Action.icon: DrawableResource
    get() = when (this) {
        Action.MessagePrivately -> Res.drawable.ic_lock
        Action.ViewProfile -> Res.drawable.ic_person
        Action.Block -> Res.drawable.ic_block
    }
