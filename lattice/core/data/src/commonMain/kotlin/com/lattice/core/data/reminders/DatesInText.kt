package com.lattice.core.data.reminders

import com.lattice.core.data.time.SHORT_MONTHS
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

/** A date somebody wrote down. [year] is the year of birth for a yearly date (mostly unknown), and always set for a one-time date. */
data class FoundDate(val label: String, val month: Int, val day: Int, val year: Int?, val repeatsYearly: Boolean)

/**
 * The exact dates in [sentence] worth keeping on [person]'s page (#59). Plain rules, so a date is never made up.
 *
 * A birthday, a birth and an anniversary repeat every year. Any other date happens once: it counts while it is ahead of
 * [today], and without a year it is the first such day from [written], the day of the entry. [others] are the
 * entry's other people: their birthday is not [person]'s.
 */
fun datesIn(sentence: String, person: String, others: List<String>, written: LocalDate, today: LocalDate): List<FoundDate> {
    val spoken = spokenDates(sentence)
    // Where one date's part of the sentence ends and the next one's starts: at the first comma or "and" between them.
    val cuts = spoken.zipWithNext { a, b -> CLAUSE_END.find(sentence.substring(a.end, b.start))?.let { a.end + it.range.first } ?: a.end }
    var past = isPast(sentence)
    return spoken.mapIndexedNotNull { i, date ->
        val before = sentence.substring(if (i == 0) 0 else cuts[i - 1], date.start)
        val after = sentence.substring(date.end, cuts.getOrNull(i) ?: sentence.length)
        // A clause without a verb of its own goes on with the one before: "went to Lisbon on March 3 and to Porto on March 8".
        val clause = before + sentence.substring(date.start, date.end) + after
        if (PAST.containsMatchIn(clause) || AHEAD.containsMatchIn(clause)) past = isPast(clause)
        when {
            // "to March 10", "or March 4th", "not March 4th"
            i > 0 && SECOND_CHOICE.matches(before) -> null

            // "is not on March 3rd"
            DENIED.containsMatchIn(before) -> null

            else -> when (val special = specialDay(before, after, person, others)) {
                Special.Unclear -> null
                is Special.Day -> yearly(date, special, past, written, today)
                null -> if (isOnlyAbout(others, clause, person)) null else once(date, past, clause, before, after, person, written, today)
            }
        }
    }.distinct()
}

private val CLAUSE_END = Regex("""[,;]|\s(?:and|but)\s""", RegexOption.IGNORE_CASE)
private val SECOND_CHOICE = Regex("""[\s,;–-]*(?:(?:and|but|to|through|thru|until|till|or|not|on)\b[\s,]*)*""", RegexOption.IGNORE_CASE)

private const val NOT = """(?:\b(?:not|never)\b|n['’]t\b)"""
private val DENIED = Regex("""$NOT(?:\s|\b(?:on|in|by|until|till|from|the)\b)*$""", RegexOption.IGNORE_CASE)
private val DENIAL = Regex(NOT, RegexOption.IGNORE_CASE)

/** [name] as words of its own: "Sam" is not in "Samantha". */
private fun wholeName(name: String, vararg options: RegexOption) = Regex("""(?<![\p{L}\p{N}])${Regex.escape(name)}(?![\p{L}\p{N}])""", options.toSet())

/** Whether [clause] names one of [others] and not [person]: "and Sam starts a new job on April 5th" is not about Mira. */
private fun isOnlyAbout(others: List<String>, clause: String, person: String): Boolean {
    fun telling(names: List<String>) = names.filter { it.length > 1 && it.lowercase() !in NO_NAME }
    // "Kim Lee" doesn't name Sam Lee.
    val rest = others.filterNot { it.equals(person, ignoreCase = true) }.sortedByDescending { it.length }
        .fold(clause) { text, other -> text.replace(wholeName(other), " ") }
    if (telling(person.split(' ') + person).any { wholeName(it, RegexOption.IGNORE_CASE).containsMatchIn(rest) }) return false
    return others.any { other -> telling(listOf(other, other.substringBefore(' '))).any { wholeName(it).containsMatchIn(clause) } }
}

/** A date as written, at [start] until [end]. A null [month] is "the 12th". */
private class SpokenDate(val start: Int, val end: Int, val month: Int?, val day: Int, val year: Int?)

private val FULL_MONTHS = listOf(
    "january", "february", "march", "april", "may", "june",
    "july", "august", "september", "october", "november", "december",
)
private const val YEAR = """(\d{4})"""
private val MONTH = "(" + (FULL_MONTHS + "sept" + SHORT_MONTHS.map { it.lowercase() }).joinToString("|") + ")"
private val MONTH_DAY = Regex("""\b$MONTH (?:the )?(\d{1,2})(st|nd|rd|th)?\b(?:,? $YEAR\b)?""", RegexOption.IGNORE_CASE)
private val DAY_MONTH = Regex("""\b(\d{1,2})(st|nd|rd|th)?(?: of)? $MONTH\b(?:,? $YEAR\b)?""", RegexOption.IGNORE_CASE)
private val ISO = Regex("""\b$YEAR-(\d{2})-(\d{2})\b""")

/** "on the 12th", but not "on the 12th floor". */
private val DAY_ALONE = Regex(
    """\b(?:on|by|until|till|from) (the (\d{1,2})(?:st|nd|rd|th))\b(?=\s*(?:$|[.,;:!?)]|(?:and|at|so|but|with|because|if|for)\b))""",
    RegexOption.IGNORE_CASE,
)

/** Words of their own in lowercase: "may 3" and "march 3" are dates only with a capital, "3rd" or a year. */
private val ALSO_WORDS = setOf("may", "march", "mar")

private fun monthNumber(name: String): Int = SHORT_MONTHS.indexOfFirst { it.equals(name.take(3), ignoreCase = true) } + 1

private fun spokenDates(sentence: String): List<SpokenDate> {
    val out = mutableListOf<SpokenDate>()
    fun add(range: IntRange, month: Int?, day: Int, year: Int?) {
        if (out.none { range.first < it.end && it.start <= range.last }) out += SpokenDate(range.first, range.last + 1, month, day, year)
    }
    fun named(match: MatchResult, month: String, day: String, ordinal: String, year: String) {
        if (month in ALSO_WORDS && ordinal.isEmpty() && year.isEmpty()) return
        add(match.range, monthNumber(month), day.toInt(), year.toIntOrNull())
    }
    ISO.findAll(sentence).forEach { add(it.range, it.groupValues[2].toInt(), it.groupValues[3].toInt(), it.groupValues[1].toInt()) }
    MONTH_DAY.findAll(sentence).forEach {
        val (month, day, ordinal, year) = it.destructured
        named(it, month, day, ordinal, year)
    }
    DAY_MONTH.findAll(sentence).forEach {
        val (day, ordinal, month, year) = it.destructured
        named(it, month, day, ordinal, year)
    }
    DAY_ALONE.findAll(sentence).forEach {
        val from =
            it.range.last + 1 - it.groupValues[1].length
        add(from..it.range.last, null, it.groupValues[2].toInt(), null)
    }
    return out.sortedBy { it.start }
}

// --- Birthdays and anniversaries ---

private const val BIRTHDAY = "Birthday"
private const val ANNIVERSARY = "Anniversary"
private val SPECIAL = Regex("""\b(?:birthday|b-day|bday|(anniversary)|(born))\b""", RegexOption.IGNORE_CASE)

/** What may stand between "birthday" and its date. "Birthday party" is something else, which happens once. */
private val ONLY_LINKS = Regex("""(?:[\s,:;.!?)(–-]|\b(?:is|was|falls|will|be|on|in|this|next|the|coming|also|always)\b)*""", RegexOption.IGNORE_CASE)

/** "Our anniversary with Mira". */
private val WITH_SOMEONE = Regex("""^\s+with\s+[\p{L}'’-]+""", RegexOption.IGNORE_CASE)

private sealed interface Special {
    /** The day that comes back. [born]: a year is the year of birth. */
    data class Day(val label: String, val born: Boolean) : Special

    /** It is about a birthday, but not surely this date's, or somebody else's. */
    data object Unclear : Special
}

/** What the date between [before] and [after] is a birthday or anniversary of. Null when it is an ordinary date. */
private fun specialDay(before: String, after: String, person: String, others: List<String>): Special? {
    val leadingUp = SPECIAL.findAll(before).lastOrNull()
    val (text, match) = when {
        leadingUp != null -> before to leadingUp
        else -> after to (SPECIAL.find(after) ?: return null)
    }
    // "March 8 is the party for Mira's birthday" is about the party.
    if (leadingUp == null && !isOnlyOwner(after.substring(0, match.range.first))) return null
    val isAnniversary = match.groupValues[1].isNotEmpty()
    val rest = text.substring(match.range.last + 1).let { if (isAnniversary) it.replaceFirst(WITH_SOMEONE, "") else it }
    if (leadingUp != null && !ONLY_LINKS.matches(rest)) {
        // "Birthday party on March 8" happens once; "born in 1990, and her trip is on March 3" says nothing sure.
        return if (CLAUSE_END.containsMatchIn(rest) || DENIAL.containsMatchIn(rest)) Special.Unclear else null
    }
    // "March 3 is Mira's birthday" ends there; "On March 3 we talked about her birthday" doesn't say when it is.
    if (leadingUp == null && (!ONLY_LINKS.matches(rest.takeWhile { it !in ",;" }) || !SAYS_WHICH_DAY.containsMatchIn(after))) return null
    val born = match.groupValues[2].isNotEmpty()
    val name = if (isAnniversary) ANNIVERSARY else BIRTHDAY
    val words = text.substring(0, match.range.first).trim().split(' ').filter { it.isNotEmpty() }
    return when (val owner = if (born) ownerOfBirth(words, person, others) else ownerOfDay(words, person, others)) {
        Owner.Person -> Special.Day(name, born)
        Owner.Writer -> if (born) Special.Unclear else null
        Owner.Other -> if (name == ANNIVERSARY) Special.Day(name, born) else Special.Unclear
        is Owner.Someone -> Special.Day("${owner.possessive.replaceFirstChar { it.uppercase() }} ${name.lowercase()}", born)
    }
}

/** Whether [words], between a date and "birthday" or "born", say only whose day it is: "is Mira's oldest son's", "is when Mira was". */
private fun isOnlyOwner(words: String): Boolean {
    val all = words.split(Regex("""[\s,:;.!?)(–-]+""")).filter { it.isNotEmpty() }
    if (all.any { it.lowercase() in setOf("for", "after", "before", "at", "with", "to", "about", "not", "never") }) return false
    val owned = all.indexOfFirst { it.lowercase() in setOf("her", "his", "their", "my", "our") || POSSESSIVE.matches(it) }
    return all.take(if (owned < 0) all.size else owned).all {
        !it[0].isLowerCase() || it in NO_NAME || it in WRITER || it in BEFORE_BORN || it in setOf("when", "day")
    }
}

private val SAYS_WHICH_DAY = Regex("""^\s*(?:is|was|:|-|–|\()""", RegexOption.IGNORE_CASE)

/** Whose day it is. */
private sealed interface Owner {
    data object Person : Owner

    /** One of the entry's other people. */
    data object Other : Owner

    /** The writer, or the writer's family. */
    data object Writer : Owner

    /** Somebody of the person's: "Son's". */
    data class Someone(val possessive: String) : Owner
}

private val WRITER = setOf("i", "we", "my")
private val NO_NAME = setOf("she", "he", "they", "who", "her", "his", "their", "our", "the", "a", "an", "this", "that", "and", "both")
private val CONTRACTIONS = setOf("it", "that", "today", "tomorrow", "there", "here", "she", "he", "who", "what", "when", "let")
private val BEFORE_BORN = setOf("was", "were", "is", "be", "being", "been", "also", "just", "actually", "really", "only", "finally", "both", "all")
private val POSSESSIVE = Regex("""(.+?)(?:['’]s|(?<=s)['’])""", RegexOption.IGNORE_CASE)

/** [words] lead up to "birthday": "Mira's", "Mira's 30th", "her". */
private fun ownerOfDay(words: List<String>, person: String, others: List<String>): Owner {
    for (at in words.indices.reversed().take(2)) {
        val word = words[at].lowercase()
        if (word in WRITER) return Owner.Writer
        if (word in NO_NAME) return Owner.Person
        val stem = POSSESSIVE.matchEntire(words[at])?.groupValues?.get(1) ?: continue
        if (stem.lowercase() in CONTRACTIONS) return Owner.Person
        return named(words.take(at) + stem, words[at], person, others)
    }
    return Owner.Person
}

/** [words] lead up to "born": "Mira was", "her son was also". */
private fun ownerOfBirth(words: List<String>, person: String, others: List<String>): Owner {
    val subject = words.dropLastWhile { it.lowercase() in BEFORE_BORN }
    val last = subject.lastOrNull()?.lowercase() ?: return Owner.Person
    return when {
        // "Not born on March 3" says no day at all.
        last in WRITER || last == "not" || last.endsWith("n't") -> Owner.Writer

        last in NO_NAME -> Owner.Person

        else -> named(subject, "${subject.last()}'s", person, others)
    }
}

/** Whom [words] end with: the longest name that fits, so "Kim Lee" is not Sam Lee. */
private fun named(words: List<String>, possessive: String, person: String, others: List<String>): Owner {
    val text = " " + words.joinToString(" ")
    fun fit(name: String): Int = (listOf(name) + name.split(' ').filter { it.length > 1 })
        .filter { text.endsWith(" $it", ignoreCase = true) }.maxOfOrNull { it.length } ?: 0
    val own = fit(person)
    val other = others.maxOfOrNull(::fit) ?: 0
    return when {
        own > other -> Owner.Person
        other > 0 -> Owner.Other
        words.getOrNull(words.size - 2)?.lowercase() in setOf("my", "our") -> Owner.Writer
        else -> Owner.Someone(possessive)
    }
}

private fun yearly(date: SpokenDate, special: Special.Day, past: Boolean, written: LocalDate, today: LocalDate): FoundDate? {
    // "Was on the 2nd" is a month that has gone, and which one isn't said.
    val month = date.month ?: nextDay(date.day, written)?.takeUnless { past }?.let { it.month.ordinal + 1 } ?: return null
    if (DateMath.dateProblem(month, date.day, date.year, true, null) != null) return null
    // "Birthday, March 3, 2027" is the next one, not the year of birth.
    val year = date.year?.takeIf { special.born && LocalDate(it, month, date.day) <= today }
    return FoundDate(special.label, month, date.day, year, true)
}

// --- One-time dates ---

/** Without a year, a day this far ahead has more likely just gone, unless the words say it is to come. */
private const val JUST_GONE_DAYS = 300
private val PAST =
    Regex("""\b(?:was|were|went|had|did|got|came|saw|met|ago|last|yesterday|took|gave|told|made|visited|started|moved|left)\b""", RegexOption.IGNORE_CASE)
private val AHEAD = Regex(
    """\b(?:is|are|will|going|has|have|starts?|starting|leaves|leaving|moves|moving|due|coming|until|next)\b|\b(?:I|she|he|it|that|we|they)['’](?:ll|re|s|m)\b""",
    RegexOption.IGNORE_CASE,
)

private fun isPast(sentence: String): Boolean = PAST.containsMatchIn(sentence) && !AHEAD.containsMatchIn(sentence)

private fun once(
    date: SpokenDate,
    past: Boolean,
    clause: String,
    before: String,
    after: String,
    person: String,
    written: LocalDate,
    today: LocalDate,
): FoundDate? {
    val on = when {
        date.year != null -> dayOrNull(date.year, date.month ?: return null, date.day)

        past -> null

        date.month == null -> nextDay(date.day, written)

        else -> (written.year..written.year + 1).firstNotNullOfOrNull { y -> dayOrNull(y, date.month, date.day)?.takeIf { it >= written } }
            ?.takeIf { written.daysUntil(it) <= JUST_GONE_DAYS || AHEAD.containsMatchIn(clause) }
    }
    if (on == null || on < today) return null
    val label = label(before, person) ?: label(after, person) ?: return null
    return FoundDate(label, on.month.ordinal + 1, on.day, on.year, false)
}

private fun dayOrNull(year: Int, month: Int, day: Int): LocalDate? =
    if (DateMath.dateProblem(month, day, year, false, null) == null) LocalDate(year, month, day) else null

/** The first [day] of a month from [from] on. */
private fun nextDay(day: Int, from: LocalDate): LocalDate? = (0..2).firstNotNullOfOrNull {
    val month = from.month.ordinal + it
    dayOrNull(from.year + month / 12, month % 12 + 1, day)?.takeIf { found -> found >= from }
}

private const val MAX_LABEL = 60
private val LEADS_TO_DATE = Regex("""(?:[\s,;:(–-]|\b(?:is|are|was|were|on|from|the|to|by|until|till)\b)+$""", RegexOption.IGNORE_CASE)
private val LEFT_OVER = Regex("""^(?:[\s,;:.!?)–-]|\b(?:and|on)\b)+""", RegexOption.IGNORE_CASE)
private val HELPING_VERB = Regex("""^(?:is|are|will be|will) """, RegexOption.IGNORE_CASE)

/** What happens on the date, from the words around it: "Mira's graduation is on" is "Graduation". Null when they say nothing. */
private fun label(words: String, person: String): String? {
    val text = words.replace(LEADS_TO_DATE, "").replace(LEFT_OVER, "").trimEnd(' ', '.', ',', '!', '?', ')')
    val names = listOf(person, person.substringBefore(' ')).distinct().joinToString("|") { Regex.escape(it) }
    val subject = Regex("""^(?:$names|she|he|they|her|his|their)(?:['’](?:s|re|ll))? """, RegexOption.IGNORE_CASE)
    val rest = text.replaceFirst(subject, "")
    val own = if (rest.startsWith("and ") || rest.startsWith("& ")) text else rest.replaceFirst(HELPING_VERB, "")
    if (own.none { it.isLetter() } || own.equals(person, ignoreCase = true)) return null
    val short = if (own.length <= MAX_LABEL) own else own.take(MAX_LABEL).substringBeforeLast(' ') + "…"
    return short.replaceFirstChar { it.uppercase() }
}
