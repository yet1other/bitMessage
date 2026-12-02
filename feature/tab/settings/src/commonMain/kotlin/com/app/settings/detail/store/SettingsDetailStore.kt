package com.app.settings.detail.store

import com.app.settings.detail.store.SettingsDetailStore.Intent
import com.app.settings.detail.store.SettingsDetailStore.State
import com.arkivanov.mvikotlin.core.store.Store
import com.instanotes.domain.model.Language
import com.instanotes.domain.model.Theme
import com.instanotes.domain.model.ThemeTarget

internal interface SettingsDetailStore : Store<Intent, State, Nothing> {

    /**
     * [State] описывает текущее состояние карты.
     */
    data class State(
        val theme: Theme = Theme.SYSTEM,
        val target: ThemeTarget = ThemeTarget.DefaultTheme,
        val language: Language = Language.English
    )

    /**
     * [Intent] представляет намерения пользователя, отправляемые в [Store] для обработки действий.
     */
    sealed interface Intent {
        data class ChangeTheme(val theme: Theme) : Intent
        data class ChangeTarget(val target: ThemeTarget) : Intent
        data class ChangeLanguage(val language: Language) : Intent
    }

    /**
     * [Action] — действия, передаваемые из [Bootstrapper] в [Executor] для обработки начальных данных или внешних событий.
     */
    sealed interface Action {
        data class ThemeLoaded(val theme: Theme) : Action
        data class TargetLoaded(val target: ThemeTarget) : Action
        data class LanguageLoaded(val language: Language) : Action
    }

    sealed interface Message {
        data class ThemeChanged(val theme: Theme) : Message
        data class TargetChanged(val target: ThemeTarget) : Message
        data class LanguageChanged(val language: Language) : Message
    }

}