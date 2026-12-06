package com.yet1other.bit.feature.groupchat

/**
 * Group limits from the design (Limits board) and ADR-024. They belong in `core:domain` with the group types in M6;
 * until then the Preview components use them.
 */
internal object GroupLimits {
    /** Group name: 48 bytes of UTF-8, hard stop (New group, Rename). */
    const val NAME_MAX_BYTES = 48

    /** Group size, including you (ADR-024). */
    const val MAX_MEMBERS = 16

    /** A group text message: the private-message limit (architecture §5.8), Send off above it. */
    const val MESSAGE_MAX_BYTES = 4_096
}

/**
 * The byte counter of the Limits board. It shows from 80 % of the limit and counts the characters that still fit,
 * measured by the last character typed (Latin 1 byte, Cyrillic 2, emoji 4). Negative once over the limit.
 */
internal object ByteLimit {
    /** Characters left, or null below 80 % of [limit]. */
    fun charsLeft(text: String, limit: Int): Int? {
        val used = text.encodeToByteArray().size
        if (used * 5 < limit * 4) return null
        val perChar = lastCharBytes(text)
        val left = limit - used
        return if (left >= 0) left / perChar else -((-left + perChar - 1) / perChar)
    }

    /** [text] cut at the last whole code point that fits [limit] bytes, so a paste never splits a surrogate pair. */
    fun fit(text: String, limit: Int): String {
        if (text.encodeToByteArray().size <= limit) return text
        var end = 0
        var bytes = 0
        while (end < text.length) {
            val pair = text[end].isHighSurrogate() && end + 1 < text.length && text[end + 1].isLowSurrogate()
            val next = if (pair) end + 2 else end + 1
            val size = text.substring(end, next).encodeToByteArray().size
            if (bytes + size > limit) break
            bytes += size
            end = next
        }
        return text.substring(0, end)
    }

    private fun lastCharBytes(text: String): Int {
        if (text.isEmpty()) return 1
        val last = text.length - 1
        val pair = text[last].isLowSurrogate() && last > 0 && text[last - 1].isHighSurrogate()
        return text.substring(if (pair) last - 1 else last).encodeToByteArray().size
    }
}
