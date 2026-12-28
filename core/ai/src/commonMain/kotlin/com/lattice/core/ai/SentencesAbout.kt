package com.lattice.core.ai

/** First words of a name that name nobody by themselves ("The neighbors", "Dr. Lee"). */
private val NO_NAME = setOf("the", "my", "our", "a", "an", "mr", "mrs", "ms", "dr", "aunt", "uncle")

/**
 * Which sentences of an entry are about whom, by the names in [people]: for each person, sentence numbers as in
 * [splitSentences] of [text]. [shown] is a sentence as the entry shows it, with names for handles; it is applied after
 * splitting, because a name can hold a period.
 *
 * A sentence goes to everyone it names. One that names nobody goes to the person named last before it in its
 * paragraph ("Lunch with Sam. She has a new job"), or to nobody when that sentence named several. With one person
 * in the entry, everything that names nobody is theirs, except what is about the writer ("I hate my new pillow").
 */
fun sentencesAbout(text: String, people: List<String>, shown: (String) -> String = { it }): List<Set<Int>> {
    val out = people.map { mutableSetOf<Int>() }
    var paragraph = -1
    var last = emptyList<Int>()
    placedSentences(text).forEachIndexed { index, sentence ->
        if (sentence.paragraph != paragraph) {
            paragraph = sentence.paragraph
            last = emptyList()
        }
        val sentenceShown = shown(sentence.text)
        val named = named(sentenceShown, people)
        if (named.isNotEmpty()) last = named
        val about = when {
            named.isNotEmpty() -> named
            isAboutTheWriter(sentenceShown) -> emptyList()
            people.size == 1 -> listOf(0)
            else -> last.takeIf { it.size == 1 }.orEmpty()
        }
        about.forEach { out[it] += index }
    }
    return out
}

private val WRITER = setOf("i", "we", "my")
private val SOMEONE = setOf("she", "he", "they")

/** For a sentence that names nobody: it starts with the writer, and has no "she" or "he" ("I heard she's moving" is about her). */
private fun isAboutTheWriter(sentence: String): Boolean {
    val words = sentence.lowercase().split(NOT_A_LETTER).filter { it.isNotEmpty() }
    return words.firstOrNull() in WRITER && words.none { it in SOMEONE }
}

private val NOT_A_LETTER = Regex("[^\\p{L}]+")

/**
 * Whom [sentence] names, by their name or its first word, spelled like the name: "will" is not Will. "Sam Lee" is only
 * Sam Lee, also when Sam Ray is in the entry.
 */
private fun named(sentence: String, people: List<String>): List<Int> {
    val full = people.indices.filter { hasWord(sentence, people[it].trim()) }
    val taken = full.map { firstWord(people[it]) }
    return people.indices.filter { i ->
        val first = firstWord(people[i])
        i in full || (first !in taken && first.length > 1 && first.lowercase() !in NO_NAME && hasWord(sentence, first))
    }
}

private fun firstWord(name: String) = name.trim().substringBefore(' ').trimEnd('.', ',')

private fun hasWord(sentence: String, word: String): Boolean {
    if (word.isEmpty()) return false
    var at = sentence.indexOf(word)
    while (at >= 0) {
        val before = sentence.getOrNull(at - 1)
        val after = sentence.getOrNull(at + word.length)
        if (before?.isLetterOrDigit() != true && after?.isLetterOrDigit() != true) return true
        at = sentence.indexOf(word, at + 1)
    }
    return false
}
