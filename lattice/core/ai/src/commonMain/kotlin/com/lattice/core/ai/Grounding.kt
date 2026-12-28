package com.lattice.core.ai

/** A sentence of the entry worth keeping, as the entry shows it. [category] is empty when the person has to pick one. */
data class GroundedSuggestion(val sentenceIndex: Int, val text: String, val category: String)

private val WORD = Regex("""[\p{L}\p{N}']+""")

/** Lowercased, with curly apostrophes as straight ones ("Sam’s" and "Sam's" compare equal). */
private fun normalized(text: String): String = text.lowercase().replace('’', '\'').replace('‘', '\'')

/** Words of [text]; an apostrophe inside a word stays ("sam's"), one at its edge (a quote) does not. */
private fun words(text: String): Sequence<String> =
    WORD.findAll(normalized(text)).map { it.value.trim('\'') }.filter { it.isNotEmpty() }

/**
 * Keeps only suggestions that are grounded in the entry: the index is in range, the category is
 * one of [SuggestionRequest.categories] (or empty), and every word of the text appears in the sentence (a text
 * with no words at all must occur in the sentence literally).
 * The returned text is always the whole sentence: a part of it can say the opposite ("dislikes tea but
 * likes coffee", #23). The returned category is the request's own spelling, not the model's.
 * Drops sentences already in [existing] and duplicates (compared lowercased, trimmed, with apostrophes
 * normalized; the shown text keeps its spelling), takes the first [max], and returns them in the entry's order.
 */
fun ground(
    request: SuggestionRequest,
    raw: List<RawSuggestion>,
    existing: Set<String>,
    max: Int = 3,
): List<GroundedSuggestion> {
    val seen = HashSet<String>()
    val known = existing.mapTo(HashSet()) { normalized(it.trim()) }
    val out = mutableListOf<GroundedSuggestion>()
    for (r in raw) {
        if (out.size >= max) break
        val sentence = request.sentences.getOrNull(r.sentenceIndex) ?: continue
        val category = if (r.category.isEmpty()) "" else request.categories.firstOrNull { it.equals(r.category, ignoreCase = true) } ?: continue
        val shown = request.readable.getOrElse(r.sentenceIndex) { sentence }.trim()
        val text = (r.text ?: sentence).trim()
        if (text.isBlank()) continue
        val words = words(text).toList()
        if (words.isEmpty()) {
            // No words to check (a symbol, an emoji): only a literal piece of the sentence passes.
            if (!sentence.contains(text)) continue
        } else {
            val sentenceWords = words(sentence).toSet()
            if (!words.all { it in sentenceWords }) continue
        }
        val key = normalized(shown)
        if (key in known || !seen.add(key)) continue
        out += GroundedSuggestion(r.sentenceIndex, shown, category)
    }
    return out.sortedBy { it.sentenceIndex }
}
