package com.yet1other.bit.ui.screens.chat.component

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString

/** A web address found in a message: where it sits in the text and the address it opens. */
internal data class MessageLink(val range: IntRange, val url: String)

/**
 * Telegram makes web addresses in a message tappable. Only http, https and bare "www." addresses are linked (a
 * bare one opens over https); other schemes stay plain text, so a message cannot hand the phone an app link.
 * Punctuation that ends a sentence is left out of the address, and so is a closing bracket with no opening one.
 */
internal fun findLinks(text: String): List<MessageLink> =
    LINK.findAll(text).mapNotNull { found ->
        var end = found.range.last + 1
        while (end > found.range.first && text[end - 1].trailing(text.substring(found.range.first, end))) end--
        val address = text.substring(found.range.first, end)
        if (address.substringAfter("://", address).removePrefix("www.").isEmpty()) return@mapNotNull null
        val url = if (address.startsWith("www.", ignoreCase = true)) "https://$address" else address
        MessageLink(found.range.first until end, url)
    }.toList()

/** [text] with its [findLinks] addresses opening on tap, drawn in [styles]. */
internal fun AnnotatedString.withLinks(styles: TextLinkStyles): AnnotatedString {
    val links = findLinks(text)
    if (links.isEmpty()) return this
    return buildAnnotatedString {
        append(this@withLinks)
        links.forEach { addLink(LinkAnnotation.Url(it.url, styles), it.range.first, it.range.last + 1) }
    }
}

private fun Char.trailing(address: String): Boolean = when (this) {
    '.', ',', ';', ':', '!', '?', '\'', '"' -> true
    ')' -> address.count { it == '(' } < address.count { it == ')' }
    ']' -> address.count { it == '[' } < address.count { it == ']' }
    else -> false
}

private val LINK = Regex("""(?i)\b(?:https?://|www\.)[^\s<>"]+""")
