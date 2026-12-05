package com.yet1other.bit.feature.chat

/**
 * The quick reaction row, in protocol order: the REACTION inner payload carries [ordinal] as its emoji index
 * (0-5, 05-wire-format §5.5). Never reorder. System emoji font; the UI names each one for screen readers
 * ("React with thumbs up", Reactions spec).
 *
 * Reactions are beyond the code: REACTION comes with M4, and Pass 5 (any emoji, several per person) needs a
 * protocol change (the emoji as UTF-8 text instead of the index, stored per message, reactor and emoji).
 */
enum class QuickReaction(val emoji: String) {
    ThumbsUp("👍"),
    RedHeart("❤️"),
    Joy("😂"),
    OpenMouth("😮"),
    Cry("😢"),
    FoldedHands("🙏"),
    ;

    companion object {
        fun of(emoji: String): QuickReaction? = entries.firstOrNull { it.emoji == emoji }
    }
}
