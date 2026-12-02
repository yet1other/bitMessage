package com.app.settings.detail.store

import com.app.settings.detail.store.SettingsDetailStore.Action
import com.app.settings.detail.store.SettingsDetailStore.Intent
import com.app.settings.detail.store.SettingsDetailStore.Message
import com.app.settings.detail.store.SettingsDetailStore.State
import com.arkivanov.mvikotlin.core.store.Reducer
import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.CoroutineBootstrapper
import com.arkivanov.mvikotlin.extensions.coroutines.CoroutineExecutor
import com.instanotes.domain.repository.LanguageRepository
import com.instanotes.domain.repository.ThemeRepository
import com.instanotes.domain.repository.ThemeTargetRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

internal class SettingsDetailStoreFactory : KoinComponent {
    private val storeFactory: StoreFactory by inject()
    private val themeRepository: ThemeRepository by inject()
    private val targetRepository: ThemeTargetRepository by inject()
    private val languageRepository: LanguageRepository by inject()

    /**
     * Создаёт и возвращает экземпляр [SettingsDetailStore].
     * Инициализирует [Store] с начальным состоянием [State] и связывает его с компонентами MVI.
     */
    @OptIn(ExperimentalUuidApi::class)
    fun create(): SettingsDetailStore =
        object : SettingsDetailStore, Store<Intent, State, Nothing> by storeFactory.create(
            name = "SettingsStore_${Uuid.random()}",
            initialState = State(),
            bootstrapper = BootstrapperImpl(themeRepository, targetRepository, languageRepository),
            executorFactory = {
                ExecutorImpl(
                    themeRepository,
                    targetRepository,
                    languageRepository
                )
            },
            reducer = ReducerImpl
        ) {}

    /**
     * [BootstrapperImpl] — отвечает за начальную загрузку событий при создании [Store].
     *
     * @param themeRepository Репозиторий для получения данных о событиях.
     */
    private class BootstrapperImpl(
        private val themeRepository: ThemeRepository,
        private val targetRepository: ThemeTargetRepository,
        private val languageRepository: LanguageRepository
    ) : CoroutineBootstrapper<Action>() {
        override fun invoke() {
            scope.launch {
                val theme = themeRepository.readTheme().first()
                val target = targetRepository.readTheme().first()
                val language = languageRepository.readLanguage().first()
                dispatch(Action.ThemeLoaded(theme))
                dispatch(Action.TargetLoaded(target))
                dispatch(Action.LanguageLoaded(language))
            }
        }
    }

    /**
     * [ReducerImpl] — обрабатывает сообщения ([Message]) и преобразует текущее состояние в новое.
     */
    private object ReducerImpl : Reducer<State, Message> {
        override fun State.reduce(msg: Message): State = when (msg) {
            is Message.ThemeChanged -> State(msg.theme)
            is Message.TargetChanged -> State(target = msg.target)
            is Message.LanguageChanged -> State(language = msg.language)
        }
    }

    /**
     * [ExecutorImpl] — обрабатывает намерения ([Intent]) и действия ([Action]).
     * Преобразует их в сообщения ([Message]) или метки ([Label]).
     */
    private class ExecutorImpl(
        private val themeRepository: ThemeRepository,
        private val targetRepository: ThemeTargetRepository,
        private val languageRepository: LanguageRepository
    ) : CoroutineExecutor<Intent, Action, State, Message, Nothing>() {
        override fun executeIntent(intent: Intent) {
            when (intent) {
                is Intent.ChangeTheme -> {
                    scope.launch {
                        themeRepository.saveTheme(intent.theme)
                        dispatch(Message.ThemeChanged(intent.theme))
                    }
                }

                is Intent.ChangeTarget -> {
                    scope.launch {
                        targetRepository.saveTheme(intent.target)
                        dispatch(Message.TargetChanged(intent.target))
                    }
                }

                is Intent.ChangeLanguage -> {
                    scope.launch {
                        languageRepository.saveLanguage(intent.language)
                        dispatch(Message.LanguageChanged(intent.language))
                    }
                }
            }
        }

        override fun executeAction(action: Action) {
            when (action) {
                is Action.ThemeLoaded -> dispatch(Message.ThemeChanged(action.theme))
                is Action.TargetLoaded -> dispatch(Message.TargetChanged(action.target))
                is Action.LanguageLoaded -> dispatch(Message.LanguageChanged(action.language))
            }
        }
    }

}