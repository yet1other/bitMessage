package com.yet1other.bit.feature.chat.sheet.emoji

import com.yet1other.bit.feature.chat.QuickReaction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EmojiCatalogTest {

    private val all = EmojiCatalog.categories.values.flatten()

    /** The wire rule (ReactionEmoji in core:messaging): 1..32 bytes, no whitespace, control or ASCII letter. */
    @Test
    fun everyEmojiIsAValidReaction() {
        val invalid = all.filterNot { entry ->
            val e = entry.emoji
            val keycap = e.length in 2..3 && e.last() == '⃣'
            e.encodeToByteArray().size in 1..32 &&
                e.none { it.isWhitespace() || it.isISOControl() } &&
                (keycap || e.none { it.code < 0x80 && it.isLetterOrDigit() })
        }
        assertTrue(invalid.isEmpty(), "invalid: ${invalid.map { it.name }}")
    }

    @Test
    fun everyEmojiAppearsOnceWithAName() {
        assertEquals(all.size, all.map { it.emoji }.toSet().size, "no duplicates")
        assertTrue(all.all { it.name.isNotBlank() && it.name != it.emoji })
        assertTrue(all.size > 500, "a full picker, not a sample")
    }

    @Test
    fun theQuickSixAreInTheCatalog() {
        val emoji = all.map { it.emoji }.toSet()
        assertTrue(QuickReaction.entries.all { it.emoji in emoji })
        assertEquals(QuickReaction.entries.map { it.emoji }, EmojiCatalog.recent)
    }

    @Test
    fun searchMatchesWordStartsInAnyOrder() {
        assertTrue(EmojiCatalog.search("fire").any { it.emoji == "🔥" })
        assertTrue(EmojiCatalog.search("FACE joy").any { it.emoji == "😂" })
        assertTrue(EmojiCatalog.search("joy face").any { it.emoji == "😂" })
        assertTrue(EmojiCatalog.search("ire").none { it.emoji == "🔥" }, "a word start, not a substring")
        assertTrue(EmojiCatalog.search("  ").isEmpty())
    }
}
