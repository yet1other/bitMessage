package com.yet1other.bit.ui.screens.chat.component

import kotlin.test.Test
import kotlin.test.assertEquals

class MessageLinksTest {

    private fun urls(text: String) = findLinks(text).map { it.url }

    @Test
    fun http_https_and_www_addresses_are_found() {
        assertEquals(
            listOf("https://example.com/a?b=1", "http://example.org", "https://www.example.net/x"),
            urls("see https://example.com/a?b=1 and http://example.org or www.example.net/x"),
        )
    }

    @Test
    fun the_range_covers_the_address_as_written() {
        val text = "go to www.example.net now"
        val link = findLinks(text).single()
        assertEquals("www.example.net", text.substring(link.range))
    }

    @Test
    fun sentence_punctuation_is_left_out() {
        assertEquals(listOf("https://example.com"), urls("Look: https://example.com."))
        assertEquals(listOf("https://example.com/x"), urls("(see https://example.com/x)"))
        assertEquals(listOf("https://en.wikipedia.org/wiki/Mesh_(networking)"), urls("https://en.wikipedia.org/wiki/Mesh_(networking)!"))
    }

    @Test
    fun other_schemes_and_bare_prefixes_stay_plain() {
        assertEquals(emptyList(), urls("intent://scan javascript:alert(1) tel:123 ftp://example.com"))
        assertEquals(emptyList(), urls("just https:// and www."))
    }
}
