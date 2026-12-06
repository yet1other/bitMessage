package com.yet1other.bit.feature.chat.store

import com.arkivanov.mvikotlin.core.store.Reducer
import com.arkivanov.mvikotlin.core.store.SimpleBootstrapper
import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.CoroutineExecutor
import com.yet1other.bit.domain.chat.ChatId
import com.yet1other.bit.domain.chat.ChatRepository
import com.yet1other.bit.domain.chat.MessageText
import com.yet1other.bit.domain.chat.SendResult
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.launch

@Inject
internal class ChatStoreFactory(
    private val storeFactory: StoreFactory,
    private val chats: ChatRepository,
) {
    fun create(chat: ChatId): ChatStore =
        object : ChatStore, Store<ChatStore.Intent, ChatStore.State, Nothing> by storeFactory.create(
            name = "ChatStore",
            initialState = ChatStore.State(),
            bootstrapper = SimpleBootstrapper(ChatStore.Action.Observe),
            executorFactory = { ExecutorImpl(chat) },
            reducer = ReducerImpl,
        ) {}

    private inner class ExecutorImpl(private val chat: ChatId) :
        CoroutineExecutor<ChatStore.Intent, ChatStore.Action, ChatStore.State, ChatStore.Msg, Nothing>() {

        override fun executeAction(action: ChatStore.Action) {
            when (action) {
                ChatStore.Action.Observe -> {
                    scope.launch { chats.chat(chat).collect { dispatch(ChatStore.Msg.HeaderLoaded(it)) } }
                    scope.launch { chats.messages(chat).collect { dispatch(ChatStore.Msg.MessagesLoaded(it)) } }
                }
            }
        }

        override fun executeIntent(intent: ChatStore.Intent) {
            when (intent) {
                is ChatStore.Intent.ChangeText -> dispatch(ChatStore.Msg.TextChanged(intent.text))
                ChatStore.Intent.Send -> send()
                is ChatStore.Intent.ToggleSelection ->
                    if (state().messages.any { it.key == intent.key }) dispatch(ChatStore.Msg.SelectionToggled(intent.key))
                ChatStore.Intent.ClearSelection -> dispatch(ChatStore.Msg.SelectionCleared)
            }
        }

        private fun send() {
            val state = state()
            if (state.committing || MessageText.normalize(state.text) == null) return
            val draft = state.text
            dispatch(ChatStore.Msg.Committing(true))
            scope.launch {
                val result = chats.sendText(chat, draft)
                // Cleared only after the commit, and only if nobody typed meanwhile.
                if (result == SendResult.Committed && state().text == draft) dispatch(ChatStore.Msg.TextChanged(""))
                dispatch(ChatStore.Msg.Committing(false))
            }
        }
    }

    private object ReducerImpl : Reducer<ChatStore.State, ChatStore.Msg> {
        override fun ChatStore.State.reduce(msg: ChatStore.Msg): ChatStore.State =
            when (msg) {
                is ChatStore.Msg.HeaderLoaded -> copy(header = msg.header)
                is ChatStore.Msg.MessagesLoaded -> {
                    // A selected message that is gone leaves the selection.
                    val keys = msg.messages.mapTo(HashSet()) { it.key }
                    copy(messages = msg.messages, selection = selection.filterTo(LinkedHashSet()) { it in keys })
                }
                is ChatStore.Msg.TextChanged -> copy(text = msg.text)
                is ChatStore.Msg.Committing -> copy(committing = msg.on)
                is ChatStore.Msg.SelectionToggled ->
                    copy(selection = if (msg.key in selection) selection - msg.key else selection + msg.key)
                ChatStore.Msg.SelectionCleared -> copy(selection = emptySet())
            }
    }
}
