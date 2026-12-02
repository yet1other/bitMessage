package com.yet1other.bit.feature.tab.chats.store

import com.arkivanov.mvikotlin.core.store.Reducer
import com.arkivanov.mvikotlin.core.store.SimpleBootstrapper
import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.CoroutineExecutor
import com.yet1other.bit.domain.chat.ChatRepository
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.launch

@Inject
internal class ChatsStoreFactory(
    private val storeFactory: StoreFactory,
    private val chats: ChatRepository,
) {
    fun create(): ChatsStore =
        object : ChatsStore, Store<Nothing, ChatsStore.State, Nothing> by storeFactory.create(
            name = "ChatsStore",
            initialState = ChatsStore.State(),
            bootstrapper = SimpleBootstrapper(ChatsStore.Action.ObserveChats),
            executorFactory = ::ExecutorImpl,
            reducer = ReducerImpl,
        ) {}

    private inner class ExecutorImpl :
        CoroutineExecutor<Nothing, ChatsStore.Action, ChatsStore.State, ChatsStore.Msg, Nothing>() {

        override fun executeAction(action: ChatsStore.Action) {
            when (action) {
                ChatsStore.Action.ObserveChats ->
                    scope.launch { chats.chats().collect { dispatch(ChatsStore.Msg.ChatsLoaded(it)) } }
            }
        }
    }

    private object ReducerImpl : Reducer<ChatsStore.State, ChatsStore.Msg> {
        override fun ChatsStore.State.reduce(msg: ChatsStore.Msg): ChatsStore.State =
            when (msg) {
                is ChatsStore.Msg.ChatsLoaded -> copy(chats = msg.chats)
            }
    }
}
