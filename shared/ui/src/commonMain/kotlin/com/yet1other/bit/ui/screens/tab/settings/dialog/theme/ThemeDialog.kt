package com.yet1other.bit.ui.screens.tab.settings.dialog.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.yet1other.bit.domain.settings.ThemeMode
import com.yet1other.bit.feature.tab.settings.dialog.theme.PreviewThemeComponent
import com.yet1other.bit.feature.tab.settings.dialog.theme.ThemeComponent
import com.yet1other.bit.resources.AppTheme
import com.yet1other.bit.resources.Res
import com.yet1other.bit.resources.theme_dark
import com.yet1other.bit.resources.theme_light
import com.yet1other.bit.resources.theme_system
import com.yet1other.bit.resources.theme_title
import com.yet1other.bit.ui.screens.tab.settings.dialog.choice.ChoiceDialog
import org.jetbrains.compose.resources.stringResource

/** C10 Theme dialog (Appearance has one setting, so no subpage): System, Light, Dark; Cancel and OK. */
@Composable
internal fun ThemeDialog(component: ThemeComponent, modifier: Modifier = Modifier) {
    ChoiceDialog(
        component = component,
        title = stringResource(Res.string.theme_title),
        modifier = modifier,
        optionLabel = { theme ->
            stringResource(
                when (theme) {
                    ThemeMode.System -> Res.string.theme_system
                    ThemeMode.Light -> Res.string.theme_light
                    ThemeMode.Dark -> Res.string.theme_dark
                },
            )
        },
    )
}

@Preview
@Composable
private fun ThemeDialogLightPreview() {
    AppTheme(darkTheme = false) { ThemeDialog(PreviewThemeComponent()) }
}

@Preview
@Composable
private fun ThemeDialogDarkPreview() {
    AppTheme(darkTheme = true) { ThemeDialog(PreviewThemeComponent(selected = ThemeMode.Dark)) }
}
