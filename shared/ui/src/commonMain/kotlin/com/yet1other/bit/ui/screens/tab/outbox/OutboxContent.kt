package com.yet1other.bit.ui.screens.tab.outbox

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.yet1other.bit.feature.tab.outbox.OutboxComponent
import com.yet1other.bit.feature.tab.outbox.PreviewOutboxComponent
import com.yet1other.bit.resources.AppTheme
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.outbox_empty
import com.yet1other.bit.ui.screens.tab.main.TabEmptyState
import org.jetbrains.compose.resources.stringResource

/** C9 Outbox until M4 brings its content: the line that explains what waits here. */
@Composable
@Suppress("UNUSED_PARAMETER") // The component gets its state with M4.
fun OutboxContent(component: OutboxComponent, modifier: Modifier = Modifier) {
    TabEmptyState(stringResource(Res.string.outbox_empty), modifier)
}

@Preview
@Composable
private fun OutboxContentPreview() {
    AppTheme { OutboxContent(PreviewOutboxComponent()) }
}
