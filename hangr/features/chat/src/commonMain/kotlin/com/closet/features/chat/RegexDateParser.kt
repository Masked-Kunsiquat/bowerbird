package com.closet.features.chat

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus

/**
 * Regex-based date extraction that backs `RegexChatDateParser` and the regex fallback in `:platform:gms`'s `MlKitChatDateParser`.
 *
 * Handles dates with one meaning:
 * - ISO:          `2026-04-04`
 * - Month Day:    `April 4`, `Apr 4th`, `4 April`, `the 4th of April`, each with or without a year
 * - Relative:     `today`, `yesterday`, `3 days ago`, `a week ago`, `Friday` and `last Friday`
 *
 * These are questions about what was worn, so a date without a year and a weekday are the latest
 * ones that aren't in the future. A month without a day ("April 2026") and a day that doesn't exist
 * give null. Everything else is left to ML Kit Entity Extraction in the full flavor.
 *
 * @param today The current date per the injected clock.
 * @return An ISO date string (`YYYY-MM-DD`) or `null` if no date can be parsed.
 */
internal fun regexParseDate(text: String, today: LocalDate): String? {
    val lower = text.lowercase()

    ISO_DATE_PATTERN.find(lower)?.let { match ->
        return try {
            LocalDate.parse(match.value).toString()
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    val monthFirst = MONTH_DAY_PATTERN.find(lower)
    val dayFirst = DAY_MONTH_PATTERN.find(lower)
    if (monthFirst != null) return date(monthFirst.groupValues[1], monthFirst.groupValues[2], monthFirst.groupValues[3], today)
    if (dayFirst != null) return date(dayFirst.groupValues[2], dayFirst.groupValues[1], dayFirst.groupValues[3], today)
    return relativeDate(lower, today)?.toString()
}

private fun date(month: String, day: String, year: String, today: LocalDate): String? {
    val monthNumber = MONTH_NAMES[month] ?: return null
    fun on(year: Int) = try {
        LocalDate(year, monthNumber, day.toInt())
    } catch (e: IllegalArgumentException) {
        null
    }
    if (year.isNotEmpty()) return on(year.toInt())?.toString()
    return on(today.year)?.let { if (it > today) on(today.year - 1) else it }?.toString()
}

private fun relativeDate(lower: String, today: LocalDate): LocalDate? {
    if ("before yesterday" in lower) return today.minus(2, DateTimeUnit.DAY)
    AGO_PATTERN.find(lower)?.let { match ->
        val (count, unit) = match.destructured
        val number = ChatRouterPatterns.parseCount(count)
        return today.minus(if (unit == "week") number * 7 else number, DateTimeUnit.DAY)
    }
    if (YESTERDAY_PATTERN.containsMatchIn(lower)) return today.minus(1, DateTimeUnit.DAY)
    if (TODAY_PATTERN.containsMatchIn(lower)) return today
    val weekday = WEEKDAY_PATTERN.find(lower) ?: return null
    if (weekday.groupValues[1].isNotEmpty()) return null
    val number = WEEKDAYS.indexOf(weekday.groupValues[2]) + 1
    val back = (today.dayOfWeek.isoDayNumber - number + 7) % 7
    return today.minus(if (back == 0) 7 else back, DateTimeUnit.DAY)
}

private const val MONTH = """(january|february|march|april|may|june|july|august|september|october|november|december|""" +
    """jan|feb|mar|apr|jun|jul|aug|sept|sep|oct|nov|dec)\b\.?"""

private val ISO_DATE_PATTERN = Regex("""\b\d{4}-\d{2}-\d{2}\b""")

// The day may not be the start of a year: "April 2026" has no day.
private val MONTH_DAY_PATTERN = Regex("""\b$MONTH\s+(\d{1,2})(?:st|nd|rd|th)?\b(?:,?\s*(\d{4})\b)?""")
private val DAY_MONTH_PATTERN = Regex("""\b(\d{1,2})(?:st|nd|rd|th)?\s+(?:of\s+)?$MONTH(?:,?\s*(\d{4})\b)?""")

private val YESTERDAY_PATTERN = Regex("""\byesterday\b""")
private val TODAY_PATTERN = Regex("""\btoday\b""")
private val AGO_PATTERN = Regex("""\b(\d{1,3}|${ChatRouterPatterns.COUNT_WORDS})\s+(day|week)s?\s+ago\b""")

private val WEEKDAYS = listOf("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday")
private val WEEKDAY_PATTERN = Regex("""\b(next |every |before |after |each )?(${WEEKDAYS.joinToString("|")})\b""")

private val MONTH_NAMES = mapOf(
    "january" to 1, "jan" to 1,
    "february" to 2, "feb" to 2,
    "march" to 3, "mar" to 3,
    "april" to 4, "apr" to 4,
    "may" to 5,
    "june" to 6, "jun" to 6,
    "july" to 7, "jul" to 7,
    "august" to 8, "aug" to 8,
    "september" to 9, "sept" to 9, "sep" to 9,
    "october" to 10, "oct" to 10,
    "november" to 11, "nov" to 11,
    "december" to 12, "dec" to 12,
)
