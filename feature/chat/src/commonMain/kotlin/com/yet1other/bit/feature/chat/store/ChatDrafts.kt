package com.yet1other.bit.feature.chat.store

import com.yet1other.bit.domain.chat.ChatId
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn

/**
 * Telegram keeps an unsent text per chat: leave a chat mid-sentence and the composer has it again when you come
 * back. Held in memory for the life of the app process only; keeping drafts across restarts needs a table in
 * core:database. Touched from the main thread only (the stores run there).
 */
@SingleIn(AppScope::class)
@Inject
internal class ChatDrafts {
    private val drafts = HashMap<ChatId, String>()

    operator fun get(chat: ChatId): String = drafts[chat].orEmpty()

    /** A blank draft is dropped, so the chat has none. */
    operator fun set(chat: ChatId, text: String) {
        if (text.isBlank()) drafts.remove(chat) else drafts[chat] = text
    }
}
