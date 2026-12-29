package com.lattice.core.data.tokens

import com.lattice.core.data.model.PersonSummary

/** A name written out in a text, at [start] until [end]. Several [people] when they share it. */
data class FoundName(val start: Int, val end: Int, val people: List<PersonSummary>)

/**
 * Finds the names of [people] in a text that could be links but are not (#38). Made once for a list of people, and
 * then asked at each keystroke.
 *
 * Plain rules, so it works on every phone. A name that is also a word ("Will", "May") is left out where it is
 * probably the word: a missed offer costs an `@`, a wrong one is a nuisance.
 */
class NameFinder(people: List<PersonSummary>) {
    private val byName = mutableMapOf<String, MutableList<PersonSummary>>()
    private val byFirstLetter: Map<Char, List<String>>

    init {
        // A handle that wouldn't be read back as this person's can't be written (an old backup may hold one).
        for (person in people.filter { TokenParser.parse("@${it.handle}").people.singleOrNull() == it.handle.lowercase() }) {
            for (name in namesOf(person)) if (name.length > 1 && !name[0].isLowerCase()) byName.getOrPut(name) { mutableListOf() } += person
        }
        byFirstLetter = byName.keys.sortedByDescending { it.length }.groupBy { it[0] }
    }

    /**
     * Each time a person's name, or its first telling word, stands in [text] as they write it, the longest name first.
     * Someone the text links already is left out, and so is an archived person. [shown] is the name shown for each
     * handle, so that an old handle counts as a link too.
     */
    fun unlinked(text: String, shown: Map<String, String> = emptyMap()): Sequence<FoundName> = sequence {
        if (byName.isEmpty()) return@sequence
        val tokens = TokenParser.scan(text)
        val linked = tokens.filter { it.kind == TokenKind.PERSON }.mapTo(HashSet()) { text.substring(it.start + 1, it.endExclusive).lowercase() }
        val linkedNames = linked.mapNotNullTo(HashSet()) { shown[it] }
        var nextToken = 0
        var at = 0
        while (at < text.length) {
            val token = tokens.getOrNull(nextToken)
            if (token != null && at >= token.start) {
                at = maxOf(at, token.endExclusive)
                nextToken++
                continue
            }
            // Only where an @handle would count as one, never over a token, and not in "O'Mira", whose mark opens no quote.
            val room = token?.start ?: text.length
            val afterApostrophe = at > 1 && text[at - 1] == '\'' && text[at - 2].isLetterOrDigit()
            val candidates = if (TokenParser.canStart(text, at) && !afterApostrophe) byFirstLetter[text[at]] else null
            val name = candidates?.firstOrNull { at + it.length <= room && isWordAt(text, at, it) }
            if (name == null) {
                at++
                continue
            }
            val start = at
            at += name.length
            if (isProbablyAWord(text, start, at, name)) continue
            val named = byName.getValue(name).filterNot { isSomeoneElse(text, start + name.length, name, it.displayName.trim()) }
            // One of two Sams is linked: the other "Sam" in the text is most likely the same one.
            if (named.any { it.handle.lowercase() in linked || it.displayName in linkedNames }) continue
            val offered = named.filterNot { it.archived }
            if (offered.isNotEmpty()) yield(FoundName(start, at, offered))
        }
    }

    /** "Sam Jones" is not Sam Lee. "Mira Friday" is Mira, and so is Mira with the name of somebody else after hers. */
    private fun isSomeoneElse(text: String, end: Int, name: String, fullName: String): Boolean {
        if (name == fullName || ' ' !in fullName || text.getOrNull(end) != ' ') return false
        var until = end + 1
        while (until < text.length && text[until].isLetter()) until++
        val next = text.substring(end + 1, until)
        return next.length > 1 && next[0].isUpperCase() && next !in fullName.split(' ') && next !in DAYS && next !in byName
    }
}

/** What [person] may be called: "Dr. Mira Calder", "Mira Calder", "Mira". */
private fun namesOf(person: PersonSummary): Set<String> {
    val full = person.displayName.trim()
    val words = full.split(' ').filter { it.isNotEmpty() }.dropWhile { it.trimEnd('.').lowercase() in NO_NAME }
    return setOfNotNull(full, words.joinToString(" "), words.firstOrNull()?.trimEnd('.', ','))
}

/** Words of a name that name nobody by themselves ("The neighbors", "Dr. Lee"). */
private val NO_NAME = setOf("the", "my", "our", "a", "an", "mr", "mrs", "ms", "miss", "mx", "dr", "prof", "aunt", "uncle")

private val MARKS = setOf(CharCategory.NON_SPACING_MARK, CharCategory.COMBINING_SPACING_MARK, CharCategory.ENCLOSING_MARK)

/** [name] stands at [at] as a word of its own: not in "Samuel", "Sam-Lee", "Sam.com" or, for a Don, "Don't". */
private fun isWordAt(text: String, at: Int, name: String): Boolean {
    if (!text.startsWith(name, at)) return false
    val next = text.getOrNull(at + name.length) ?: return true
    val afterNext = text.getOrNull(at + name.length + 1)
    return when {
        next.isLetterOrDigit() || next == '_' || next == '@' || next.category in MARKS -> false
        next in "-./" -> afterNext?.isLetterOrDigit() != true
        next in "'’" -> afterNext != 't'
        else -> true
    }
}

private val MONTHS = setOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
private val DAYS = MONTHS + setOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
private val ALSO_WORDS = MONTHS +
    setOf("Will", "Mark", "Grace", "Hope", "Faith", "Joy", "Rose", "Art", "Bill", "Rich") +
    setOf("Pat", "Sue", "Drew", "Chase", "Skip", "Miles", "Dawn", "Summer", "Autumn") +
    setOf("An", "Can", "Do", "Go", "He", "In", "My", "No", "On", "Or", "So", "To", "We")
private val BEFORE_A_MONTH = setOf("in", "on", "since", "last", "next", "this", "until", "till", "by", "of", "early", "late", "mid", "every") +
    setOf("during", "between", "around", "through", "before", "after")

private fun isProbablyAWord(text: String, at: Int, end: Int, name: String): Boolean {
    if (name !in ALSO_WORDS) return false
    // "Will's birthday" is a name wherever it stands.
    if (text.getOrNull(end)?.let { it in "'’" } == true) return false
    var before = at - 1
    while (before >= 0 && text[before] != '\n' && (text[before].isWhitespace() || text[before] in TokenParser.OPENERS)) before--
    if (before < 0 || text[before] in ".!?:\n-*•") return true
    if (name !in MONTHS) return false
    // "15 June", "in June", "June 15"
    if (text[before].isDigit()) return true
    var wordStart = before
    while (wordStart > 0 && text[wordStart - 1].isLetter()) wordStart--
    return text.substring(wordStart, before + 1).lowercase() in BEFORE_A_MONTH || (text.getOrNull(end) == ' ' && text.getOrNull(end + 1)?.isDigit() == true)
}
