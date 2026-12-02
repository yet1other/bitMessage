package com.yet1other.bit.feature.home.store

import com.arkivanov.mvikotlin.core.store.Reducer
import com.arkivanov.mvikotlin.core.store.SimpleBootstrapper
import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.CoroutineExecutor
import com.yet1other.bit.domain.chat.ChatRepository
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.launch

@Inject
internal class HomeStoreFactory(
    private val storeFactory: StoreFactory,
    private val chats: ChatRepository,
) {
    fun create(): HomeStore =
        object : HomeStore, Store<Nothing, HomeStore.State, Nothing> by storeFactory.create(
            name = "HomeStore",
            initialState = HomeStore.State(),
            bootstrapper = SimpleBootstrapper(HomeStore.Action.ObserveChats),
            executorFactory = ::ExecutorImpl,
            reducer = ReducerImpl,
        ) {}

    private inner class ExecutorImpl :
        CoroutineExecutor<Nothing, HomeStore.Action, HomeStore.State, HomeStore.Msg, Nothing>() {

        override fun executeAction(action: HomeStore.Action) {
            when (action) {
                HomeStore.Action.ObserveChats ->
                    scope.launch { chats.chats().collect { dispatch(HomeStore.Msg.ChatsLoaded(it)) } }
            }
        }
    }

    private object ReducerImpl : Reducer<HomeStore.State, HomeStore.Msg> {
        override fun HomeStore.State.reduce(msg: HomeStore.Msg): HomeStore.State =
            when (msg) {
                is HomeStore.Msg.ChatsLoaded -> copy(chats = msg.chats)
            }
    }
}
