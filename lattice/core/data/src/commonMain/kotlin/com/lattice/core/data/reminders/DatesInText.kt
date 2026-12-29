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
    val special = specialDay(sentence, spoken)
    return spoken.mapIndexedNotNull { i, date ->
        if (special != null && special.date == i) {
            special.on(date, person, others, written, today)
        } else {
            // What belongs to this date: the text since the one before it, and up to the next.
            val before = sentence.substring(if (i == 0) 0 else spoken[i - 1].end, date.start)
            val after = sentence.substring(date.end, spoken.getOrNull(i + 1)?.start ?: sentence.length)
            once(date, sentence, before, after, person, written, today)
        }
    }.distinct()
}

/** A date as written, at [start] until [end]. A null [month] is "the 12th". */
private class SpokenDate(val start: Int, val end: Int, val month: Int?, val day: Int, val year: Int?)

private val FULL_MONTHS = listOf(
    "january", "february", "march", "april", "may", "june",
    "july", "august", "september", "october", "november", "december",
)
private const val YEAR = """((?:19|20)\d{2})"""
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

/** "Mira's birthday", "the son's 30th birthday": whose it is (if it says), then the day. */
private val SPECIAL = Regex("""(?:([\p{L}]+['’]s?|my) (?:[\p{L}\p{N}]+ )?)?\b(birthday|b-day|bday|anniversary)\b""", RegexOption.IGNORE_CASE)
private val BORN = Regex("""(?:([\p{L}]+) )?(?:was |were )?\bborn\b""", RegexOption.IGNORE_CASE)

/** "birthday party": something that happens once. */
private val EVENT =
    Regex("""^(?:['’]s)? (?:party|dinner|lunch|brunch|breakfast|drinks|trip|weekend|celebration|present|gift|cake|card)\b""", RegexOption.IGNORE_CASE)
private val NOT_AN_OWNER = setOf("she", "he", "they", "who", "was", "were", "is", "and", "be", "being")

/** The day that comes back, and which of the sentence's dates it is about. */
private class SpecialDay(val date: Int, val name: String, val owner: String?, val born: Boolean) {
    fun on(date: SpokenDate, person: String, others: List<String>, written: LocalDate, today: LocalDate): FoundDate? {
        val month = date.month ?: nextDay(date.day, written)?.month?.let { it.ordinal + 1 } ?: return null
        // A birthday is one person's; an anniversary may be of two people here.
        val whose = owner?.trimEnd('s')?.trimEnd('\'', '’')
        val label = when {
            whose == null || isIn(whose, owner, person) -> name
            others.any { isIn(whose, owner, it) } -> if (name == ANNIVERSARY) name else return null
            else -> "${owner.replaceFirstChar { it.uppercase() }} ${name.lowercase()}"
        }
        // "Birthday, March 3, 2027" is the next one, not the year of birth.
        val year = date.year?.takeIf { born && DateMath.dateProblem(month, date.day, it, false, null) == null && LocalDate(it, month, date.day) <= today }
        if (DateMath.dateProblem(month, date.day, year, true, null) != null) return null
        return FoundDate(label, month, date.day, year, true)
    }

    private fun isIn(whose: String, owner: String, name: String): Boolean =
        name.split(' ').any { it.equals(whose, ignoreCase = true) || it.equals(owner.trimEnd('\'', '’'), ignoreCase = true) }
}

private const val BIRTHDAY = "Birthday"
private const val ANNIVERSARY = "Anniversary"

private fun specialDay(sentence: String, dates: List<SpokenDate>): SpecialDay? {
    if (dates.isEmpty()) return null
    val named = SPECIAL.findAll(sentence).firstOrNull {
        !it.groupValues[1].equals("my", ignoreCase = true) &&
            !EVENT.containsMatchIn(sentence.substring(it.range.last + 1))
    }
    val born = if (named == null) BORN.find(sentence) else null
    val match = named ?: born ?: return null
    // The date said after it, or else the one before it ("March 3 is Mira's birthday").
    val at = dates.indexOfFirst { it.start > match.range.last }.takeIf { it >= 0 } ?: dates.lastIndex
    if (born != null) {
        val subject = born.groupValues[1].takeIf { it.isNotEmpty() && it.lowercase() !in NOT_AN_OWNER }
        return SpecialDay(at, BIRTHDAY, subject?.let { "$it's" }, born = true)
    }
    val name = if (match.groupValues[2].equals(ANNIVERSARY, ignoreCase = true)) ANNIVERSARY else BIRTHDAY
    return SpecialDay(at, name, match.groupValues[1].ifEmpty { null }, born = false)
}

// --- One-time dates ---

/** Without a year, a day this far ahead has more likely just gone. */
private const val JUST_GONE_DAYS = 300
private val PAST =
    Regex("""\b(?:was|were|went|had|did|got|came|saw|met|ago|last|yesterday|took|gave|told|made|visited|started|moved|left)\b""", RegexOption.IGNORE_CASE)
private val AHEAD =
    Regex(
        """\b(?:is|are|will|going|has|have|starts?|starting|leaves|leaving|moves|moving|due|coming|until|by|next)\b|['’](?:ll|re|s)\b""",
        RegexOption.IGNORE_CASE,
    )

private fun once(date: SpokenDate, sentence: String, before: String, after: String, person: String, written: LocalDate, today: LocalDate): FoundDate? {
    val on = when {
        date.year != null -> dayOrNull(date.year, date.month ?: return null, date.day)

        PAST.containsMatchIn(sentence) && !AHEAD.containsMatchIn(sentence) -> null

        date.month == null -> nextDay(date.day, written)

        else -> (written.year..written.year + 1).firstNotNullOfOrNull { y -> dayOrNull(y, date.month, date.day)?.takeIf { it >= written } }
            ?.takeIf { written.daysUntil(it) <= JUST_GONE_DAYS }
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
private val LEADS_TO_DATE = Regex("""(?:[\s,;:(–-]|\b(?:is|are|on|from|the)\b)+$""", RegexOption.IGNORE_CASE)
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
