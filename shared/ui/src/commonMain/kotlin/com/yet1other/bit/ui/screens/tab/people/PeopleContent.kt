package com.yet1other.bit.ui.screens.tab.people

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.yet1other.bit.feature.tab.people.PeopleComponent
import com.yet1other.bit.feature.tab.people.PreviewPeopleComponent
import com.yet1other.bit.resources.AppTheme
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.people_empty
import com.yet1other.bit.ui.screens.tab.main.TabEmptyState
import org.jetbrains.compose.resources.stringResource

/** C6 People until M3 brings its content: the line that explains what appears here. */
@Composable
@Suppress("UNUSED_PARAMETER") // The component gets its state with M3.
fun PeopleContent(component: PeopleComponent, modifier: Modifier = Modifier) {
    TabEmptyState(stringResource(Res.string.people_empty), modifier)
}

@Preview
@Composable
private fun PeopleContentPreview() {
    AppTheme { PeopleContent(PreviewPeopleComponent()) }
}
