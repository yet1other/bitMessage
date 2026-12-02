package com.yet1other.bit.feature.tab.settings.store

import com.arkivanov.mvikotlin.core.store.Store
import com.yet1other.bit.domain.identity.MyIdentity
import com.yet1other.bit.domain.settings.ThemeMode
import com.yet1other.bit.feature.tab.settings.SettingsComponent.Dialog
import com.yet1other.bit.feature.tab.settings.SettingsComponent.Page

internal interface SettingsStore : Store<SettingsStore.Intent, SettingsStore.State, Nothing> {

    sealed interface Intent {
        data object ToggleFingerprint : Intent
        data class Open(val page: Page) : Intent
        data class Show(val dialog: Dialog?) : Intent
        data object Edit : Intent
        data class ChangeNickname(val text: String) : Intent
        data object SaveNickname : Intent
        data class SelectTheme(val mode: ThemeMode) : Intent
    }

    data class State(
        val identity: MyIdentity? = null,
        val theme: ThemeMode = ThemeMode.System,
        val page: Page = Page.Main,
        val fingerprintOpen: Boolean = false,
        val dialog: Dialog? = null,
    )

    sealed interface Action {
        data object Observe : Action
    }

    sealed interface Msg {
        data class IdentityLoaded(val identity: MyIdentity?) : Msg
        data class ThemeLoaded(val theme: ThemeMode) : Msg
        data class PageChanged(val page: Page) : Msg
        data object FingerprintToggled : Msg
        data class DialogChanged(val dialog: Dialog?) : Msg
    }
}
