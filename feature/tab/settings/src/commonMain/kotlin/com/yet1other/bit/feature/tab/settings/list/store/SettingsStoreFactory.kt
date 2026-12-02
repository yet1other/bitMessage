package com.yet1other.bit.feature.tab.settings.store

import com.arkivanov.mvikotlin.core.store.Reducer
import com.arkivanov.mvikotlin.core.store.SimpleBootstrapper
import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.CoroutineExecutor
import com.yet1other.bit.domain.identity.IdentityRepository
import com.yet1other.bit.domain.identity.IdentityState
import com.yet1other.bit.domain.identity.Nickname
import com.yet1other.bit.domain.settings.SettingsRepository
import com.yet1other.bit.feature.tab.settings.SettingsComponent.Dialog
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.launch

@Inject
internal class SettingsStoreFactory(
    private val storeFactory: StoreFactory,
    private val identity: IdentityRepository,
    private val settings: SettingsRepository,
) {
    fun create(): SettingsStore =
        object : SettingsStore, Store<SettingsStore.Intent, SettingsStore.State, Nothing> by storeFactory.create(
            name = "SettingsStore",
            initialState = SettingsStore.State(),
            bootstrapper = SimpleBootstrapper(SettingsStore.Action.Observe),
            executorFactory = { ExecutorImpl() },
            reducer = ReducerImpl,
        ) {}

    private inner class ExecutorImpl :
        CoroutineExecutor<SettingsStore.Intent, SettingsStore.Action, SettingsStore.State, SettingsStore.Msg, Nothing>() {

        override fun executeAction(action: SettingsStore.Action) {
            scope.launch {
                identity.state.collect { dispatch(SettingsStore.Msg.IdentityLoaded((it as? IdentityState.Ready)?.identity)) }
            }
            scope.launch { settings.theme.collect { dispatch(SettingsStore.Msg.ThemeLoaded(it)) } }
        }

        override fun executeIntent(intent: SettingsStore.Intent) {
            when (intent) {
                SettingsStore.Intent.ToggleFingerprint -> dispatch(SettingsStore.Msg.FingerprintToggled)
                is SettingsStore.Intent.Open -> dispatch(SettingsStore.Msg.PageChanged(intent.page))
                is SettingsStore.Intent.Show -> dispatch(SettingsStore.Msg.DialogChanged(intent.dialog))
                SettingsStore.Intent.Edit -> dispatch(
                    SettingsStore.Msg.DialogChanged(Dialog.EditNickname(state().identity?.nickname.orEmpty(), error = false)),
                )
                is SettingsStore.Intent.ChangeNickname -> (state().dialog as? Dialog.EditNickname)?.let {
                    dispatch(SettingsStore.Msg.DialogChanged(it.copy(text = intent.text, error = false)))
                }
                SettingsStore.Intent.SaveNickname -> save()
                is SettingsStore.Intent.SelectTheme -> {
                    dispatch(SettingsStore.Msg.DialogChanged(null))
                    scope.launch { settings.setTheme(intent.mode) }
                }
            }
        }

        private fun save() {
            val edit = state().dialog as? Dialog.EditNickname ?: return
            if (Nickname.normalize(edit.text) == null) {
                dispatch(SettingsStore.Msg.DialogChanged(edit.copy(error = true)))
                return
            }
            scope.launch {
                if (identity.rename(edit.text)) dispatch(SettingsStore.Msg.DialogChanged(null))
            }
        }
    }

    private object ReducerImpl : Reducer<SettingsStore.State, SettingsStore.Msg> {
        override fun SettingsStore.State.reduce(msg: SettingsStore.Msg): SettingsStore.State =
            when (msg) {
                is SettingsStore.Msg.IdentityLoaded -> copy(identity = msg.identity)
                is SettingsStore.Msg.ThemeLoaded -> copy(theme = msg.theme)
                is SettingsStore.Msg.PageChanged -> copy(page = msg.page)
                SettingsStore.Msg.FingerprintToggled -> copy(fingerprintOpen = !fingerprintOpen)
                is SettingsStore.Msg.DialogChanged -> copy(dialog = msg.dialog)
            }
    }
}
