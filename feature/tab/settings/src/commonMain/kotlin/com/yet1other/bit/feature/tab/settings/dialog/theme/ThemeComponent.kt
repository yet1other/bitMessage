package com.yet1other.bit.feature.tab.settings.dialog.theme

import com.arkivanov.decompose.ComponentContext
import com.yet1other.bit.domain.settings.ThemeMode
import com.yet1other.bit.feature.tab.settings.dialog.choice.ChoiceComponent

/** C10 Theme dialog (Appearance has one setting, so no subpage): System, Light, Dark; Cancel and OK. */
interface ThemeComponent : ChoiceComponent<ThemeMode> {

    fun interface Factory {
        /** [selected]: the current theme. */
        operator fun invoke(
            componentContext: ComponentContext,
            selected: ThemeMode,
            onOutput: (ChoiceComponent.Output<ThemeMode>) -> Unit,
        ): ThemeComponent
    }
}
