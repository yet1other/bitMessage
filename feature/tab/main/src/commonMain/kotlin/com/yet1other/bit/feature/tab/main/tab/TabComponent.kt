package com.yet1other.bit.feature.main.tab

import com.app.list.ListComponent
import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.value.Value
import com.yet1other.bit.feature.tab.settings.SettingsComponent

interface TabComponent {
    val childStack: Value<ChildStack<*, MainChild>>

    fun openNotePanels()
    fun openCalendar()
    fun openSettings()

    sealed class MainChild {
        class NotesChild(val component: ListComponent) : MainChild()
        class SettingsChild(val component: SettingsComponent) : MainChild()
    }

    fun interface Factory {
        operator fun invoke(componentContext: ComponentContext, onBack: () -> Unit): SettingsComponent
    }
}