package com.yet1other.bit.feature.chat.store

import com.yet1other.bit.domain.chat.ChatMessage
import com.yet1other.bit.domain.chat.MessageKey

/**
 * The messages that hold [query] (trimmed, ignoring case), oldest first as in the list. A blank query matches
 * nothing. The search runs over the messages the chat already holds; it reads no other storage.
 */
internal fun searchMatches(messages: List<ChatMessage>, query: String): List<MessageKey> {
    val needle = query.trim()
    if (needle.isEmpty()) return emptyList()
    return messages.mapNotNull { message -> message.key.takeIf { message.text.contains(needle, ignoreCase = true) } }
}
