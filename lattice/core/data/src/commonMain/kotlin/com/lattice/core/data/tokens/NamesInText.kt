package com.lattice.core.data.tokens

import com.lattice.core.data.model.PersonSummary

/** A name written out in a text, at [start] until [end]. Several [people] when they share it. */
data class FoundName(val start: Int, val end: Int, val people: List<PersonSummary>) {
    /** The handle that links [person] here in [text]: a nickname's own, spelled as written, so that the word stays (#418). */
    fun handleFor(person: PersonSummary, text: String): String {
        val written = text.substring(start, end)
        val nickname = person.nicknames.firstOrNull { it.name.equals(written, ignoreCase = true) } ?: return person.handle
        return written.replace(' ', '_').takeIf { it.lowercase() == nickname.handle } ?: nickname.handle
    }

    /**
     * [text] with [person]'s handle over this name; null if a token would be lost: a name that ends in a quote may be what
     * lets the next "#coffee" be one.
     */
    fun linkedIn(text: String, person: PersonSummary): String? = text.replaceRange(start, end, "@${handleFor(person, text)}")
        .takeIf { TokenParser.scan(it).size == TokenParser.scan(text).size + 1 }
}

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

    /** Nicknames, in lowercase: unlike a name, one is found either way, because "mom" is how many write it. */
    private val byNickname = mutableMapOf<String, MutableList<PersonSummary>>()
    private val nicknamesByFirstLetter: Map<Char, List<String>>

    init {
        for (person in people) {
            for ((name, handle) in person.nicknames) if (name.isNotEmpty() && isReadable(handle)) byNickname.getOrPut(lower(name)) { mutableListOf() } += person
        }
        nicknamesByFirstLetter = byNickname.keys.sortedByDescending { it.length }.groupBy { it[0] }
        for (person in people.filter { isReadable(it.handle) }) {
            for (name in namesOf(person.displayName)) if (name.length > 1 && !name[0].isLowerCase()) byName.getOrPut(name) { mutableListOf() } += person
        }
        byFirstLetter = byName.keys.sortedByDescending { it.length }.groupBy { it[0] }
    }

    /**
     * Each time a person's name, or its first telling word, stands in [text] as they write it, the longest name first.
     * A nickname is not theirs in "her mom" or "Anna's mom". Someone the text links already is left out, and so is an archived person. [shown] is the name shown for each
     * handle, so that an old handle counts as a link too.
     */
    fun unlinked(text: String, shown: Map<String, String> = emptyMap()): Sequence<FoundName> = sequence {
        if (byName.isEmpty() && byNickname.isEmpty()) return@sequence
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
            val canStart = canStartName(text, at)
            val name = if (canStart) byFirstLetter[text[at]]?.firstOrNull { at + it.length <= room && isWordAt(text, at, it) } else null
            val nickname = if (canStart && !isNotMine(text, at)) nicknameAt(text, at, room) else null
            val length = maxOf(name?.length ?: 0, nickname?.length ?: 0)
            if (length == 0) {
                at++
                continue
            }
            val start = at
            at += length
            val written = text.substring(start, at)
            if (isProbablyAWord(text, start, at, written)) continue
            val byTheirNickname = if (nickname?.length == length) byNickname.getValue(nickname) else emptyList()
            val called = (byTheirNickname + (if (name?.length == length) byName.getValue(name) else emptyList())).distinctBy { it.id }
            val named = called.filterNot { isSomeoneElse(text, at, written, it.displayName.trim()) }
            // One of two Sams is linked: the other "Sam" in the text is most likely the same one.
            if (named.any { it.isLinked(linked) || it.displayName in linkedNames }) continue
            val offered = named.filterNot { it.archived }
            if (offered.isNotEmpty()) yield(FoundName(start, at, offered))
        }
    }

    /** The longest nickname that stands at [at]. One letter needs its capital: "J called". */
    private fun nicknameAt(text: String, at: Int, room: Int = text.length): String? = text.getOrNull(at)?.let { first ->
        nicknamesByFirstLetter[first.lowercaseChar()]
            ?.firstOrNull { at + it.length <= room && (it.length > 1 || !first.isLowerCase()) && isWordAt(text, at, it, ignoreCase = true) }
    }

    /** "Sam Jones" is not Sam Lee. "Mira Friday" is Mira, and so is Mira with the name of somebody else after hers. */
    private fun isSomeoneElse(text: String, end: Int, name: String, fullName: String): Boolean {
        if (name == fullName || ' ' !in fullName || text.getOrNull(end) != ' ') return false
        var until = end + 1
        while (until < text.length && text[until].isLetter()) until++
        val next = text.substring(end + 1, until)
        return next.length > 1 && next[0].isUpperCase() && next !in fullName.split(' ') && next !in DAYS && next !in byName && nicknameAt(text, end + 1) == null
    }
}

private fun PersonSummary.isLinked(handles: Set<String>) = handle.lowercase() in handles || nicknames.any { it.handle in handles }

/** Where a link can stand for [name] at [at]: somebody added as it is found here again. Not in "O'Mira", whose mark opens no quote. */
internal fun canBeLinked(text: String, at: Int, name: String): Boolean = canStartName(text, at) && isWordAt(text, at, name)

private fun canStartName(text: String, at: Int): Boolean {
    val afterApostrophe = at > 1 && text[at - 1] == '\'' && text[at - 2].isLetterOrDigit()
    return TokenParser.canStart(text, at) && !afterApostrophe
}

/** False for a handle that wouldn't be read back as it is, so it can't be written (an old backup may hold one). */
private fun isReadable(handle: String) = TokenParser.parse("@$handle").people.singleOrNull() == handle.lowercase()

/** One char for one, so that a length still fits the text. */
private fun lower(name: String) = CharArray(name.length) { name[it].lowercaseChar() }.concatToString()

/** The nickname at [at] is somebody else's: "her mom", "Anna's mom", "a mom". "My mom" and "it's Mom" are fine. */
internal fun isNotMine(text: String, at: Int): Boolean {
    var wordEnd = at
    while (wordEnd > 0 && text[wordEnd - 1].isWhitespace() && text[wordEnd - 1] != '\n') wordEnd--
    if (wordEnd == at) return false
    var wordStart = wordEnd
    while (wordStart > 0 && !text[wordStart - 1].isWhitespace()) wordStart--
    val before = text.substring(wordStart, wordEnd).lowercase().replace('’', '\'').trimStart { !it.isLetterOrDigit() }
    return when {
        before in SOMEONES -> true
        before in ARTICLES -> text[at].isLowerCase()
        before.endsWith("'s") -> before.dropLast(2) !in IS
        else -> before.endsWith("s'")
    }
}

private val SOMEONES = setOf("her", "his", "their", "your", "whose")
private val ARTICLES = setOf("a", "an", "the", "another", "every", "some", "any", "no")

/** With "'s" these say "is" or "us", not whose. */
private val IS = setOf("it", "that", "this", "he", "she", "here", "there", "where", "what", "who", "how", "when", "let", "one", "everyone", "nobody")

/** What somebody named [displayName] may be called: "Dr. Mira Calder", "Mira Calder", "Mira". */
internal fun namesOf(displayName: String): Set<String> {
    val full = displayName.trim()
    val words = full.split(' ').filter { it.isNotEmpty() }.dropWhile { it.trimEnd('.').lowercase() in NO_NAME }
    return setOfNotNull(full, words.joinToString(" "), words.firstOrNull()?.trimEnd('.', ','))
}

/** Words of a name that name nobody by themselves ("The neighbors", "Dr. Lee"). */
private val NO_NAME = setOf("the", "my", "our", "a", "an", "mr", "mrs", "ms", "miss", "mx", "dr", "prof", "aunt", "uncle")

internal val MARKS = setOf(CharCategory.NON_SPACING_MARK, CharCategory.COMBINING_SPACING_MARK, CharCategory.ENCLOSING_MARK)

/** [name] stands at [at] as a word of its own: not in "Samuel", "Sam-Lee", "Sam.com" or, for a Don, "Don't". */
private fun isWordAt(text: String, at: Int, name: String, ignoreCase: Boolean = false): Boolean {
    if (!text.startsWith(name, at, ignoreCase)) return false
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
internal val DAYS = MONTHS + setOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
internal val ALSO_WORDS = MONTHS +
    setOf("Will", "Mark", "Grace", "Hope", "Faith", "Joy", "Rose", "Art", "Bill", "Rich") +
    setOf("Pat", "Sue", "Drew", "Chase", "Skip", "Miles", "Dawn", "Summer", "Autumn") +
    setOf("A", "An", "Can", "Do", "Go", "He", "In", "My", "No", "On", "Or", "So", "To", "We")
private val BEFORE_A_MONTH = setOf("in", "on", "since", "last", "next", "this", "until", "till", "by", "of", "early", "late", "mid", "every") +
    setOf("during", "between", "around", "through", "before", "after")

private fun isProbablyAWord(text: String, at: Int, end: Int, name: String): Boolean {
    // Nobody nicknamed "I" is worth an offer in every sentence.
    if (name == "I") return true
    // A nickname that is also a word ("will", "WILL") is the word, unless it is written as a name.
    val titled = name.lowercase().replaceFirstChar { it.uppercaseChar() }
    if (name != titled && titled in ALSO_WORDS) return true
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
