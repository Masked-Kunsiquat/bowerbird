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
 * in the entry, everything that names nobody is theirs.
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
        val named = named(shown(sentence.text), people)
        if (named.isNotEmpty()) last = named
        val about = when {
            named.isNotEmpty() -> named
            people.size == 1 -> listOf(0)
            else -> last.takeIf { it.size == 1 }.orEmpty()
        }
        about.forEach { out[it] += index }
    }
    return out
}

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
