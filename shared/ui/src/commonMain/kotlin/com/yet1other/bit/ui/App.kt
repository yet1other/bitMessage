package com.yet1other.bit.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.yet1other.bit.domain.settings.ThemeMode
import com.yet1other.bit.feature.root.RootComponent
import com.yet1other.bit.resources.AppTheme
import com.yet1other.bit.ui.common.rememberReduceMotion
import com.yet1other.bit.ui.screens.root.RootContent

/** The UI entry point for every platform: Android's MainActivity and iOS's IosApp. */
@Composable
fun App(root: RootComponent) {
    val theme by root.theme.subscribeAsState()
    val dark = when (theme) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
    AppTheme(darkTheme = dark, reduceMotion = rememberReduceMotion()) {
        RootContent(root)
    }
}
