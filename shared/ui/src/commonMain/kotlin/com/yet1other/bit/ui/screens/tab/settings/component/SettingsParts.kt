package com.yet1other.bit.ui.screens.tab.settings.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonShapes
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yet1other.bit.resources.AppTokens
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.ic_chevron_right
import com.yet1other.bit.resources.settings_date
import com.yet1other.bit.resources.settings_month_1
import com.yet1other.bit.resources.settings_month_10
import com.yet1other.bit.resources.settings_month_11
import com.yet1other.bit.resources.settings_month_12
import com.yet1other.bit.resources.settings_month_2
import com.yet1other.bit.resources.settings_month_3
import com.yet1other.bit.resources.settings_month_4
import com.yet1other.bit.resources.settings_month_5
import com.yet1other.bit.resources.settings_month_6
import com.yet1other.bit.resources.settings_month_7
import com.yet1other.bit.resources.settings_month_8
import com.yet1other.bit.resources.settings_month_9
import com.yet1other.bit.ui.common.GroupedListDefaults
import com.yet1other.bit.ui.common.rememberAppMotion
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Settings rows are at least 72 dp high (Settings.dc.html: padding 12/16, title and summary). */
internal val SettingsRowMinHeight = 72.dp

/**
 * M3 Expressive button shapes for a button [height]: the corner morphs on press, except under reduce motion, where
 * only the state layer shows (A11y-motion).
 */
@Composable
internal fun settingsButtonShapes(height: Dp = ButtonDefaults.MinHeight): ButtonShapes {
    val shapes = ButtonDefaults.shapesFor(height)
    return if (rememberAppMotion().reduceMotion) ButtonDefaults.shapes(shapes.shape, shapes.shape) else shapes
}

/** The 24 dp leading icon of a settings row. */
@Composable
internal fun SettingsRowIcon(painter: Painter, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Icon(painter, contentDescription = null, tint = tint, modifier = Modifier.size(AppTokens.Size.icon))
}

/** The trailing chevron of a row that opens a page. Decorative. */
@Composable
internal fun SettingsChevron() {
    Icon(
        painter = painterResource(Res.drawable.ic_chevron_right),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(AppTokens.Size.icon),
    )
}

/**
 * A grouped settings row that can show as selected (the open page beside the list on a wide window). Same shapes
 * and colours as GroupedListItem; selected rows take secondary-container.
 */
@Composable
internal fun SettingsNavRow(
    index: Int,
    count: Int,
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    leadingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    supportingContent: (@Composable () -> Unit)? = null,
    titleModifier: Modifier = Modifier,
    titleColor: Color = Color.Unspecified,
) {
    val colors = MaterialTheme.colorScheme
    SegmentedListItem(
        onClick = onClick,
        shapes = GroupedListDefaults.shapes(index, count),
        // Only the open page's row says "selected"; the others say nothing (no "not selected" on every row).
        modifier = modifier
            .fillMaxWidth()
            .then(if (selected) Modifier.semantics { this.selected = true } else Modifier),
        leadingContent = leadingContent,
        trailingContent = trailingContent,
        supportingContent = supportingContent,
        colors = if (selected) {
            ListItemDefaults.segmentedColors(
                containerColor = colors.secondaryContainer,
                contentColor = colors.onSecondaryContainer,
                leadingContentColor = colors.onSecondaryContainer,
                trailingContentColor = colors.onSecondaryContainer,
                supportingContentColor = colors.onSecondaryContainer,
            )
        } else {
            ListItemDefaults.segmentedColors(containerColor = GroupedListDefaults.rowColor)
        },
    ) {
        Text(title, color = titleColor, modifier = titleModifier)
    }
}

/** A note under a group: a 20 dp icon and body-small text ([padding] 8/16/16 by default, as under the card). */
@Composable
internal fun SettingsNote(
    icon: Painter,
    text: String,
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 16.dp),
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(padding),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            painter = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(AppTokens.Size.iconMedium),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
    }
}

/** "12 Nov" for a verified, paired or blocked date. */
@Composable
internal fun settingsDate(date: LocalDate): String {
    // ISO yyyy-MM-dd: reads the day without depending on the kotlinx-datetime property name.
    val day = date.toString().substringAfterLast('-').toIntOrNull() ?: 1
    return stringResource(Res.string.settings_date, day, stringResource(Months[date.month.ordinal]))
}

private val Months = listOf(
    Res.string.settings_month_1, Res.string.settings_month_2, Res.string.settings_month_3,
    Res.string.settings_month_4, Res.string.settings_month_5, Res.string.settings_month_6,
    Res.string.settings_month_7, Res.string.settings_month_8, Res.string.settings_month_9,
    Res.string.settings_month_10, Res.string.settings_month_11, Res.string.settings_month_12,
)
