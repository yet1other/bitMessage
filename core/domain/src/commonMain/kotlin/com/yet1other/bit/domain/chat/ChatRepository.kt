package com.yet1other.bit.domain.chat

import kotlinx.coroutines.flow.Flow

interface ChatRepository {
    /** Home rows, most recent activity first; emits again after every change. */
    fun chats(): Flow<List<ChatSummary>>

    fun chat(id: ChatId): Flow<ChatHeader?>

    /** Messages of one chat in display order (architecture §6.3). */
    fun messages(id: ChatId): Flow<List<ChatMessage>>

    /**
     * Returns once the message is committed (it is in [messages] then); delivery goes on in the background.
     * [replyTo] quotes a message of the same chat.
     */
    suspend fun sendText(chat: ChatId, text: String, replyTo: MessageKey? = null): SendResult
}

sealed interface SendResult {
    data object Committed : SendResult
    data object Invalid : SendResult
    data object NoSuchChat : SendResult
}
