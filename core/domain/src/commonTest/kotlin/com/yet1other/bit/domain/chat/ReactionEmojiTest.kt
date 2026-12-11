package com.yet1other.bit.domain.chat

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReactionEmojiTest {

    @Test
    fun emojiOfEveryShapeAreReactions() {
        listOf(
            "👍", "❤️", "❤", "😂", "🔥", "©️", "™️", "⭐",
            "👍🏽", // skin tone
            "👨‍👩‍👧‍👦", // ZWJ family, 25 B
            "🏳️‍🌈", // ZWJ with VS16
            "🇬🇪", // regional indicator pair
            "🏴󠁧󠁢󠁳󠁣󠁴\uDB40\uDC7F", // tag sequence (Scotland)
            "1️⃣", "#⃣", "*️⃣", // keycaps
        ).forEach { assertTrue(ReactionEmoji.isValid(it), "valid: $it") }
    }

    @Test
    fun everyShapeOfOneEmojiPasses() {
        listOf(
            "👩‍❤️‍💋‍👨", // kiss: four elements, the longest chain
            "🧑🏻‍❤️‍💋‍🧑🏿", // kiss with two skin tones: 35 B, the longest emoji
            "👩‍❤️‍👨", // couple with heart
            "👨‍👩‍👧", "👩‍👩‍👦‍👦", "🧑‍🧑‍🧒‍🧒", // families, people repeated
            "🧑🏻‍🤝‍🧑🏿", "🫱🏻‍🫲🏼", // two skin tones in one sequence
            "👩🏽‍💻", "🏃🏻‍♀️", "⛹🏿‍♂️", "🚶‍➡️", // a toned person with an object, a sign or a direction
            "🏴‍☠️", "🏳️‍⚧️", "👁️‍🗨️", "😮‍💨", "❤️‍🔥", "🐈‍⬛", // other ZWJ sequences
            "🇺🇸", "🇯🇵", "🇺🇦", // flags
            tagFlag("gbeng"), tagFlag("gbwls"), // England and Wales
            "👍🏿", // thumbs up, darkest tone
        ).forEach { assertTrue(ReactionEmoji.isValid(it), "valid: $it") }
    }

    @Test
    fun wordsPunctuationAndInvisibleCharactersAreNot() {
        listOf(
            "да", "привет", "中文", "ok", "!!!", "$$", "<>", "1", "#",
            "‮", // RIGHT-TO-LEFT OVERRIDE
            "​", // ZERO WIDTH SPACE
            "️", "‍", "⃣", "🏽", // a joiner or modifier alone
            "👍‮", "👍​", "👍да", "👍 ", // an emoji with something else
            "1x⃣", "1⃣⃣", "11⃣", // broken keycaps
            "\uD83D", // a lone surrogate
            "", " ",
            "👍".repeat(9), // 36 B, over the limit
        ).forEach { assertFalse(ReactionEmoji.isValid(it), "invalid: ${it.map { c -> c.code.toString(16) }}") }
    }

    @Test
    fun severalEmojiOrHiddenTextInOneReactionAreNot() {
        listOf(
            "👍".repeat(8), // eight thumbs in 32 B: one reaction must not carry eight
            "👍👍", "😂🔥", "👍🏽👍🏽", // emoji side by side
            "🇬🇪🇬🇪", "🇬🇪🇺🇸", "🇬", "🇬🇪🇺", // stacked or broken flags
            "1⃣1⃣", "👍1⃣", // keycap with something else
            "👍" + tags("secrets"), // tags after an emoji carry 7 hidden letters
            "👍" + tags("hi") + "\uDB40\uDC7F", // the same, closed with the cancel tag
            "🏴" + tags("hidden") + "\uDB40\uDC7F", // a tag flag that is not England, Scotland or Wales
            "🏴" + tags("gbsct"), // Scotland without its cancel tag
            tagFlag("gbsct") + "👍", // something after a tag flag
            "👍🏻🏻", "👍🏻️", "👍️️", // two modifiers on one element
            "👍‍👍‍👍‍👍‍👍", // five elements: no recommended sequence is that long
            "👍‍", "‍👍", "👍‍‍👍", // a joiner at an end, or two in a row
            "🇬🇪‍🇺🇸", "1⃣‍👍", // flags and keycaps do not join
            "🇦🇦", "🇽🇽", "🇿🇿", // regional indicators that are no recommended flag
        ).forEach { assertFalse(ReactionEmoji.isValid(it), "invalid: ${it.map { c -> c.code.toString(16) }}") }
    }

    @Test
    fun everyRecommendedFlagPasses() {
        val flags = ReactionEmojiData.FLAGS.chunked(2)
        assertEquals(258, flags.size)
        flags.forEach { code ->
            val flag = buildString { code.forEach { appendCodePoint(0x1F1E6 + (it - 'A')) } }
            assertTrue(ReactionEmoji.isValid(flag), "flag $code")
        }
    }

    /** ASCII letters as tag characters, U+E0000 + the letter's code. */
    private fun tags(text: String): String = buildString {
        text.forEach { appendCodePoint(0xE0000 + it.code) }
    }

    private fun tagFlag(name: String): String = "🏴" + tags(name) + "\uDB40\uDC7F"

    private fun StringBuilder.appendCodePoint(point: Int) {
        val v = point - 0x10000
        append((0xD800 + (v shr 10)).toChar())
        append((0xDC00 + (v and 0x3FF)).toChar())
    }
}
