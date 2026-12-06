package com.yet1other.bit.ui.screens.tab.people.page.newgroup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.Preview
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.yet1other.bit.feature.tab.people.page.newgroup.NewGroupComponent
import com.yet1other.bit.feature.tab.people.page.newgroup.PreviewNewGroupComponent
import com.yet1other.bit.resources.AppTheme
import com.yet1other.bit.resources.AppTokens
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.ic_lock
import com.yet1other.bit.resources.ic_radar
import com.yet1other.bit.resources.people_create
import com.yet1other.bit.resources.people_create_unavailable
import com.yet1other.bit.resources.people_group_name
import com.yet1other.bit.resources.people_group_name_error
import com.yet1other.bit.resources.people_group_name_help
import com.yet1other.bit.resources.people_group_note
import com.yet1other.bit.resources.people_invite_section
import com.yet1other.bit.resources.people_invite_section_label
import com.yet1other.bit.resources.people_no_one
import com.yet1other.bit.resources.people_new_group
import com.yet1other.bit.ui.screens.tab.people.PeopleHeader
import com.yet1other.bit.ui.screens.tab.people.PeopleNote
import com.yet1other.bit.ui.screens.tab.people.component.PersonRow
import com.yet1other.bit.ui.screens.tab.people.page.newchat.PageBar
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * C8 New group, a full-screen page: Close, the title and Create; the Group name field ("Members see this name",
 * "Enter a group name" on error); the lock note; "Invite people in this area · 2 of 15 selected" with a checkbox
 * per person. Unselected people lock once the group is full. Create is greyed while the name error shows.
 */
@Composable
fun NewGroupContent(
    component: NewGroupComponent,
    modifier: Modifier = Modifier,
) {
    val model by component.model.subscribeAsState()
    val colors = MaterialTheme.colorScheme
    Column(
        modifier
            .fillMaxSize()
            .background(colors.surface)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        PageBar(
            title = stringResource(Res.string.people_new_group),
            onClose = component::onCloseClicked,
            action = { CreateButton(enabled = model.canCreate, onClick = component::onCreateClicked) },
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = AppTokens.Spacing.space200),
        ) {
            item(key = "fields", contentType = "fields") {
                GroupFields(
                    name = model.name,
                    nameError = model.nameError,
                    maxMembers = model.maxMembers,
                    onNameChanged = component::onNameChanged,
                )
            }
            item(key = "header", contentType = "header") {
                PeopleHeader(
                    text = stringResource(Res.string.people_invite_section, model.selectedCount, model.maxMembers),
                    label = stringResource(Res.string.people_invite_section_label, model.selectedCount, model.maxMembers),
                )
            }
            if (model.people.isEmpty()) {
                item(key = "note", contentType = "note") {
                    PeopleNote(stringResource(Res.string.people_no_one), icon = Res.drawable.ic_radar)
                }
            }
            val full = model.selectedCount >= model.maxMembers
            items(model.people, key = { "p-${it.person.chat.value}" }, contentType = { "person" }) { candidate ->
                val enabled = candidate.selected || !full
                PersonRow(
                    person = candidate.person,
                    onClick = { component.onPersonToggled(candidate.person.chat) },
                    enabled = enabled,
                    clickModifier = Modifier.toggleable(
                        value = candidate.selected,
                        enabled = enabled,
                        role = Role.Checkbox,
                        onValueChange = { component.onPersonToggled(candidate.person.chat) },
                    ),
                    trailing = { Checkbox(checked = candidate.selected, onCheckedChange = null, enabled = enabled) },
                )
            }
            item(key = "bottom", contentType = "inset") {
                Box(Modifier.windowInsetsBottomHeight(WindowInsets.safeDrawing))
            }
        }
    }
}

/** The small filled Create button; greyed, it says why ("Create, unavailable until the group has a name"). */
@Composable
private fun CreateButton(enabled: Boolean, onClick: () -> Unit) {
    val unavailable = stringResource(Res.string.people_create_unavailable)
    Button(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(),
        enabled = enabled,
        modifier = if (enabled) Modifier else Modifier.semantics { contentDescription = unavailable },
    ) {
        Text(stringResource(Res.string.people_create))
    }
}

/** The filled Group name field with its help or error line, then the lock note. */
@Composable
private fun GroupFields(
    name: String,
    nameError: Boolean,
    maxMembers: Int,
    onNameChanged: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.padding(
            start = AppTokens.Spacing.space200,
            end = AppTokens.Spacing.space200,
            top = AppTokens.Spacing.space100,
        ),
        verticalArrangement = Arrangement.spacedBy(AppTokens.Spacing.space200),
    ) {
        TextField(
            value = name,
            onValueChange = onNameChanged,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(Res.string.people_group_name)) },
            supportingText = {
                Text(
                    stringResource(if (nameError) Res.string.people_group_name_error else Res.string.people_group_name_help),
                )
            },
            isError = nameError,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done,
            ),
            singleLine = true,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(AppTokens.Spacing.space150),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(Res.drawable.ic_lock),
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(AppTokens.Size.icon),
            )
            Text(
                // The limit counts you: 15 others make 16 members.
                text = stringResource(Res.string.people_group_note, maxMembers + 1),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

@Preview
@Composable
private fun NewGroupLightPreview() {
    AppTheme(darkTheme = false) { NewGroupContent(PreviewNewGroupComponent()) }
}

@Preview
@Composable
private fun NewGroupDarkPreview() {
    AppTheme(darkTheme = true) { NewGroupContent(PreviewNewGroupComponent()) }
}

@Preview
@Composable
private fun NewGroupErrorPreview() {
    AppTheme(darkTheme = false) { NewGroupContent(PreviewNewGroupComponent(error = true)) }
}

@Preview
@Composable
private fun NewGroupErrorDarkPreview() {
    AppTheme(darkTheme = true) { NewGroupContent(PreviewNewGroupComponent(error = true)) }
}
