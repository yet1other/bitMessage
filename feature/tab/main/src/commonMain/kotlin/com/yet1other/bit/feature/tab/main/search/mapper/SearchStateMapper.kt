package com.yet1other.bit.feature.tab.main.search.mapper

import com.yet1other.bit.domain.chat.ChatSummary
import com.yet1other.bit.feature.tab.main.search.SearchComponent
import com.yet1other.bit.feature.tab.main.search.store.SearchStore

/** N3: up to four people in range under Nearby now. */
internal const val NEARBY_MAX = 4

internal fun SearchStore.State.toModel(origin: SearchComponent.Origin): SearchComponent.Model =
    SearchComponent.Model(
        origin = origin,
        query = query,
        nearby = chats.filter { it.nearby }.take(NEARBY_MAX).map { it.toPerson() },
        recents = recents,
        results = searched.takeIf { query.isNotBlank() && it.isNotBlank() }
            ?.let { SearchComponent.Results(query = it, chats = chats.search(it)) },
    )

/**
 * Case-insensitive on the name, then on the last message. Names that start with the query come first, then names
 * that contain it, then chats found by their last message; inside each group the repository's order (most recent
 * activity first) stays.
 */
internal fun List<ChatSummary>.search(query: String): List<SearchComponent.ChatHit> {
    val needle = query.trim()
    if (needle.isEmpty()) return emptyList()
    return mapNotNull { chat ->
        val name = chat.peerCode.indexOf(needle, ignoreCase = true)
        val line = chat.lastMessage?.text
        val inLine = if (name < 0) line?.indexOf(needle, ignoreCase = true) ?: -1 else -1
        val rank = when {
            name == 0 -> 0
            name > 0 -> 1
            inLine >= 0 -> 2
            else -> return@mapNotNull null
        }
        rank to chat.toHit(
            nameMatch = name.takeIf { it >= 0 }?.let { it until it + needle.length },
            line = line,
            lineMatch = inLine.takeIf { it >= 0 }?.let { it until it + needle.length },
        )
    }.sortedBy { it.first }.map { it.second }
}

private fun ChatSummary.toPerson() = SearchComponent.Person(
    id = id,
    name = peerCode,
    initials = peerCode.take(1),
    colorIndex = peerColorIndex(peerCode),
)

private fun ChatSummary.toHit(nameMatch: IntRange?, line: String?, lineMatch: IntRange?) = SearchComponent.ChatHit(
    id = id,
    name = peerCode,
    initials = peerCode.take(1),
    colorIndex = peerColorIndex(peerCode),
    nearby = nearby,
    nameMatch = nameMatch,
    line = line,
    lineMatch = lineMatch,
)

/** Same identity colour as the Chats rows: the first fingerprint byte mod 8. */
private fun peerColorIndex(peerCode: String): Int? = peerCode.take(2).toIntOrNull(16)?.mod(8)
