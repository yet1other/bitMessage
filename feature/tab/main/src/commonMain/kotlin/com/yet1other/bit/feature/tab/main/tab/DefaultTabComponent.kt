package com.yet1other.bit.feature.main.tab

import com.app.calendar.list.DefaultCalendarListComponent
import com.app.list.DefaultListComponent
import com.app.settings.SettingType
import com.app.settings.list.DefaultSettingsComponent
import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.router.stack.StackNavigation
import com.arkivanov.decompose.router.stack.bringToFront
import com.arkivanov.decompose.router.stack.childStack
import com.arkivanov.decompose.value.Value
import com.badoo.reaktive.observable.Observable
import kotlin.time.Instant
import kotlinx.serialization.Serializable

class DefaultTabComponent(
    componentContext: ComponentContext,

    private val onAddEditNoteClicked: (Long?) -> Unit,
    private val selectedNoteId: Observable<Long?>,

    private val onOpenSettingDetails: (SettingType) -> Unit,
    private val selectedSetting: Observable<SettingType?>,

    private val isDetailVisible: Observable<Boolean>,

    private val selectedCalendar: Observable<Instant?>,
    private val onDateClicked: (Instant) -> Unit,
    ) : ComponentContext by componentContext, TabComponent {

    private val navigation = StackNavigation<MainConfig>()
    override val childStack: Value<ChildStack<*, TabComponent.MainChild>> =
        childStack(
            source = navigation,
            serializer = MainConfig.serializer(),
            initialConfiguration = MainConfig.Note,
            childFactory = ::createChild,
            handleBackButton = false
        )

    private fun createChild(
        config: MainConfig,
        componentContext: ComponentContext,
    ): TabComponent.MainChild = when (config) {
        MainConfig.Note -> TabComponent.MainChild.NotesChild(
            DefaultListComponent(
                componentContext = componentContext,
                onAddEditNoteClicked = onAddEditNoteClicked,
                selectedNoteId = selectedNoteId
            )
        )

        MainConfig.Calendar -> TabComponent.MainChild.CalendarChild(
            DefaultCalendarListComponent(
                componentContext = componentContext,
                isDetailVisible = isDetailVisible,

                selectedCalendar = selectedCalendar,
                onDateClicked = onDateClicked
            )
        )

        MainConfig.Settings -> TabComponent.MainChild.SettingsChild(
            DefaultSettingsComponent(
                componentContext = componentContext,
                selectedSetting = selectedSetting,
                onOpenSettingDetails = onOpenSettingDetails
            )
        )
    }

    override fun openNotePanels() {
        navigation.bringToFront(MainConfig.Note)
    }

    override fun openCalendar() {
        navigation.bringToFront(MainConfig.Calendar)
    }

    override fun openSettings() {
        navigation.bringToFront(MainConfig.Settings)
    }

    @Serializable
    private sealed interface MainConfig {
        @Serializable
        data object Note : MainConfig

        @Serializable
        data object Calendar : MainConfig

        @Serializable
        data object Settings : MainConfig
    }

}