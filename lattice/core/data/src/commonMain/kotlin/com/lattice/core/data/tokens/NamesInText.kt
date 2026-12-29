package com.lattice.core.data.tokens

import com.lattice.core.data.model.PersonSummary

/** A name written out in a text, at [start] until [end]. Several [people] when they share it. */
data class FoundName(val start: Int, val end: Int, val people: List<PersonSummary>)

/**
 * The names in [text] that could be links but are not (#38): each time a person's name, or its first telling word, is
 * written like the name, the longest name first. Someone the text links already is left out, and so is an archived person.
 *
 * Plain rules, so it works on every phone. A name that is also a word ("Will", "May") is left out where it is
 * probably the word: a missed offer costs an `@`, a wrong one is a nuisance.
 */
fun unlinkedNames(text: String, people: List<PersonSummary>): List<FoundName> {
    if (text.isBlank()) return emptyList()
    val byName = mutableMapOf<String, MutableList<PersonSummary>>()
    for (person in people) {
        val full = person.displayName.trim()
        for (name in setOf(full, callName(full))) if (name.length > 1 && !name[0].isLowerCase()) byName.getOrPut(name) { mutableListOf() } += person
    }
    if (byName.isEmpty()) return emptyList()
    val byFirstLetter = byName.keys.sortedByDescending { it.length }.groupBy { it[0] }

    val linked = TokenParser.parse(text).people
    val tokens = TokenParser.scan(text).iterator()
    var token = if (tokens.hasNext()) tokens.next() else null
    val found = mutableListOf<FoundName>()
    var at = 0
    while (at < text.length) {
        while (token != null && token.endExclusive <= at) token = if (tokens.hasNext()) tokens.next() else null
        if (token != null && at >= token.start) {
            at = token.endExclusive
            continue
        }
        // Only where an @handle would count as one.
        val name = if (TokenParser.canStart(text, at)) byFirstLetter[text[at]]?.firstOrNull { isWordAt(text, at, it) } else null
        if (name == null) {
            at++
            continue
        }
        val end = at + name.length
        val named = byName.getValue(name).filterNot { isSomeoneElse(text, end, name, it.displayName.trim()) }
        // One of two Sams is linked: the other "Sam" in the text is most likely the same one.
        if (named.none { it.handle.lowercase() in linked } && !isProbablyAWord(text, at, end, name)) {
            named.filterNot { it.archived }.takeIf { it.isNotEmpty() }?.let { found += FoundName(at, end, it) }
        }
        at = end
    }
    return found
}

/** Words of a name that name nobody by themselves ("The neighbors", "Dr. Lee"). */
private val NO_NAME = setOf("the", "my", "our", "a", "an", "mr", "mrs", "ms", "dr", "aunt", "uncle")

private fun callName(name: String) = name.split(' ').map { it.trimEnd('.', ',') }.firstOrNull { it.isNotEmpty() && it.lowercase() !in NO_NAME }.orEmpty()

/** [name] stands at [at] as a word of its own: not in "Samuel", "Sam-Lee" or "Sam.com". */
private fun isWordAt(text: String, at: Int, name: String): Boolean {
    if (!text.startsWith(name, at)) return false
    val next = text.getOrNull(at + name.length) ?: return true
    if (next.isLetterOrDigit() || next == '_' || next == '@') return false
    return next !in "-./" || text.getOrNull(at + name.length + 1)?.isLetterOrDigit() != true
}

/** "Sam Jones" is not Sam Lee. */
private fun isSomeoneElse(text: String, end: Int, name: String, fullName: String): Boolean {
    if (name == fullName || ' ' !in fullName || text.getOrNull(end) != ' ') return false
    val next = text.substring(end + 1).takeWhile { it.isLetter() }
    return next.length > 1 && next[0].isUpperCase() && !fullName.contains(next)
}

private val MONTHS = setOf("April", "May", "June", "August")
private val ALSO_WORDS = MONTHS +
    setOf("Will", "Mark", "Grace", "Hope", "Faith", "Joy", "Rose", "Art", "Bill", "Rich") +
    setOf("Pat", "Sue", "Drew", "Chase", "Skip", "Miles", "Dawn", "Summer", "Autumn")
private val BEFORE_A_MONTH = setOf("in", "on", "since", "last", "next", "this", "until", "till", "by", "of", "early", "late", "mid", "every")

private fun isProbablyAWord(text: String, at: Int, end: Int, name: String): Boolean {
    if (name !in ALSO_WORDS) return false
    val before = text.substring(0, at).trimEnd { (it.isWhitespace() && it != '\n') || it in TokenParser.OPENERS }
    if (before.isEmpty() || before.last() in ".!?:\n") return true
    if (name !in MONTHS) return false
    return before.takeLastWhile { it.isLetter() }.lowercase() in BEFORE_A_MONTH || text.substring(end).trimStart().firstOrNull()?.isDigit() == true
}
