package com.yet1other.bit.ui.screens.tab.settings.about

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.yet1other.bit.feature.tab.settings.about.AboutComponent
import com.yet1other.bit.feature.tab.settings.about.PreviewAboutComponent
import com.yet1other.bit.resources.AppTheme
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.about_protocol
import com.yet1other.bit.resources.about_version
import com.yet1other.bit.resources.action_back
import com.yet1other.bit.resources.ic_arrow_back
import com.yet1other.bit.resources.ic_info
import com.yet1other.bit.resources.ic_lan
import com.yet1other.bit.resources.settings_about
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** C10 About subpage. [showBack]: false when it is shown next to the settings list. */
@Composable
fun AboutContent(component: AboutComponent, modifier: Modifier = Modifier, showBack: Boolean = true) {
    val model by component.model.subscribeAsState()

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    if (showBack) {
                        IconButton(onClick = component::onBackClicked) {
                            Icon(painterResource(Res.drawable.ic_arrow_back), stringResource(Res.string.action_back))
                        }
                    }
                },
                title = { Text(stringResource(Res.string.settings_about)) },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState())) {
            ListItem(
                leadingContent = { Icon(painterResource(Res.drawable.ic_info), null) },
                headlineContent = { Text(stringResource(Res.string.about_version)) },
                supportingContent = { Text(model.version) },
            )
            ListItem(
                leadingContent = { Icon(painterResource(Res.drawable.ic_lan), null) },
                headlineContent = { Text(stringResource(Res.string.about_protocol)) },
                supportingContent = { Text(model.protocolVersion.toString()) },
            )
        }
    }
}

@Preview
@Composable
private fun AboutPreview() {
    AppTheme { AboutContent(PreviewAboutComponent()) }
}
