package com.yet1other.bit.ui.screens.chat.component

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SearchHighlightedTest {

    private val style = SpanStyle(background = Color.Yellow)

    @Test
    fun every_occurrence_is_marked_ignoring_case() {
        val text = searchHighlighted("Ok, see you. OK!", " ok ", style)
        assertEquals("Ok, see you. OK!", text.text)
        assertEquals(listOf(0 to 2, 13 to 15), text.spanStyles.map { it.start to it.end })
    }

    @Test
    fun a_blank_or_absent_query_marks_nothing() {
        assertTrue(searchHighlighted("hello", "  ", style).spanStyles.isEmpty())
        assertTrue(searchHighlighted("hello", null, style).spanStyles.isEmpty())
    }

    @Test
    fun text_without_the_query_is_unchanged() {
        val text = searchHighlighted("hello", "bye", style)
        assertEquals("hello", text.text)
        assertTrue(text.spanStyles.isEmpty())
    }
}
