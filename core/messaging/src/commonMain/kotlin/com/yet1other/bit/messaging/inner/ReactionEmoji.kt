package com.yet1other.bit.messaging.inner

/**
 * What may be sent as a reaction (ADR draft 2026-12-11): 1..32 bytes of UTF-8 with no ASCII letter or digit, no
 * whitespace and no control character. Any emoji fits, including skin tones, flags, ZWJ sequences and keycaps (a
 * digit, # or * before U+20E3); a word does not, so a reaction chip never shows text a peer typed.
 */
object ReactionEmoji {
    const val MAX_BYTES = 32

    fun isValid(emoji: String): Boolean {
        val size = emoji.encodeToByteArray().size
        if (size !in 1..MAX_BYTES) return false
        if (emoji.any { it.isWhitespace() || it.isISOControl() }) return false
        val keycap = emoji.length in 2..3 && emoji.last() == KEYCAP && emoji[0] in KEYCAP_BASES
        return keycap || emoji.none { it.code < 0x80 && it.isLetterOrDigit() }
    }

    private const val KEYCAP = '\u20E3'
    private const val KEYCAP_BASES = "0123456789#*"
}
