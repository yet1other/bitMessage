package com.yet1other.bit.ui

import androidx.compose.runtime.Composable
import com.yet1other.bit.feature.root.RootComponent
import com.yet1other.bit.resources.AppTheme
import com.yet1other.bit.ui.root.RootContent

/** The UI entry point for every platform: Android's MainActivity and iOS's IosApp. */
@Composable
fun App(root: RootComponent) {
    AppTheme {
        RootContent(root)
    }
}
