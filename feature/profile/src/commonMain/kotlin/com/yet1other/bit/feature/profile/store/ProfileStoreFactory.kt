package com.yet1other.bit.feature.profile.store

import com.arkivanov.mvikotlin.core.store.Reducer
import com.arkivanov.mvikotlin.core.store.SimpleBootstrapper
import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.CoroutineExecutor
import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.domain.chat.ChatRepository
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.launch

@Inject
internal class ProfileStoreFactory(
    private val storeFactory: StoreFactory,
    private val chats: ChatRepository,
) {
    fun create(chat: ChatId): ProfileStore =
        object : ProfileStore, Store<Nothing, ProfileStore.State, Nothing> by storeFactory.create(
            name = "ProfileStore",
            initialState = ProfileStore.State(),
            bootstrapper = SimpleBootstrapper(ProfileStore.Action.Observe),
            executorFactory = { ExecutorImpl(chat) },
            reducer = ReducerImpl,
        ) {}

    private inner class ExecutorImpl(private val chat: ChatId) :
        CoroutineExecutor<Nothing, ProfileStore.Action, ProfileStore.State, ProfileStore.Msg, Nothing>() {

        override fun executeAction(action: ProfileStore.Action) {
            when (action) {
                ProfileStore.Action.Observe -> scope.launch {
                    chats.chat(chat).collect { dispatch(ProfileStore.Msg.HeaderLoaded(it)) }
                }
            }
        }
    }

    private object ReducerImpl : Reducer<ProfileStore.State, ProfileStore.Msg> {
        override fun ProfileStore.State.reduce(msg: ProfileStore.Msg): ProfileStore.State =
            when (msg) {
                is ProfileStore.Msg.HeaderLoaded -> copy(header = msg.header)
            }
    }
}
