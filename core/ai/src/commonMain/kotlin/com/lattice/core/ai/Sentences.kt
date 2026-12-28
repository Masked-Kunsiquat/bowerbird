package com.lattice.core.ai

/** One sentence of an entry, and which paragraph it stands in (a blank line starts a new one). */
internal data class PlacedSentence(val text: String, val paragraph: Int)

/**
 * Splits [text] on newlines, and on `.`, `!` or `?` followed by whitespace. Trims, drops blanks,
 * keeps the punctuation.
 */
fun splitSentences(text: String): List<String> = placedSentences(text).map { it.text }

internal fun placedSentences(text: String): List<PlacedSentence> {
    val out = mutableListOf<PlacedSentence>()
    var paragraph = 0
    for (line in text.replace("\r\n", "\n").split('\n', '\r')) {
        if (line.isBlank()) {
            paragraph++
            continue
        }
        var start = 0
        for (i in line.indices) {
            val ends = i == line.lastIndex || (line[i] in ".!?" && line[i + 1].isWhitespace())
            if (!ends) continue
            val sentence = line.substring(start, i + 1).trim()
            if (sentence.isNotEmpty()) out += PlacedSentence(sentence, paragraph)
            start = i + 1
        }
    }
    return out
}
