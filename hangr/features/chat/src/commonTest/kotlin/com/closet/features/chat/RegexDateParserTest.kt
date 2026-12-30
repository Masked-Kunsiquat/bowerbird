package com.closet.features.chat

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.datetime.LocalDate

class RegexDateParserTest {

    // Pinned clock date: a yearless date must take its year from here, not the machine clock.
    private val today = LocalDate(2031, 6, 15)
    private val currentYear = today.year

    // ─── ISO dates ────────────────────────────────────────────────────────────

    @Test
    fun `ISO date string is returned as-is`() {
        assertEquals("2026-04-04", regexParseDate("2026-04-04", today))
    }

    @Test
    fun `ISO date embedded in a sentence is extracted`() {
        assertEquals("2026-04-04", regexParseDate("what did i wear on 2026-04-04 last year", today))
    }

    @Test
    fun `an ISO date that doesn't exist returns null`() {
        assertNull(regexParseDate("2026-13-01", today))
        assertNull(regexParseDate("what did i wear on 2026-02-30", today))
    }

    // ─── Month Day patterns ───────────────────────────────────────────────────

    @Test
    fun `full month name and day uses current year`() {
        val expected = "${currentYear.toString().padStart(4, '0')}-04-04"
        assertEquals(expected, regexParseDate("April 4", today))
    }

    @Test
    fun `ordinal suffix is stripped`() {
        val expected = "${currentYear.toString().padStart(4, '0')}-04-04"
        assertEquals(expected, regexParseDate("April 4th", today))
    }

    @Test
    fun `abbreviated month name is recognized`() {
        val expected = "${currentYear.toString().padStart(4, '0')}-04-04"
        assertEquals(expected, regexParseDate("Apr 4", today))
    }

    @Test
    fun `explicit year overrides current year`() {
        assertEquals("2025-04-04", regexParseDate("april 4, 2025", today))
    }

    @Test
    fun `input is case-insensitive`() {
        val expected = "${currentYear.toString().padStart(4, '0')}-04-04"
        assertEquals(expected, regexParseDate("APRIL 4", today))
    }

    @Test
    fun `all full month names are recognized`() {
        val months = listOf(
            "january" to 1, "february" to 2, "march" to 3, "april" to 4,
            "may" to 5, "june" to 6, "july" to 7, "august" to 8,
            "september" to 9, "october" to 10, "november" to 11, "december" to 12,
        )
        months.forEach { (name, num) ->
            val expected = "${if (num > 6) currentYear - 1 else currentYear}-${num.toString().padStart(2, '0')}-01"
            assertEquals(expected, regexParseDate("$name 1", today), "Failed for: $name")
        }
    }

    @Test
    fun `all abbreviated month names are recognized`() {
        // "may" has no distinct abbreviation — it is its own full form.
        val abbrevs = listOf(
            "jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4,
            "jun" to 6, "jul" to 7, "aug" to 8, "sep" to 9,
            "oct" to 10, "nov" to 11, "dec" to 12,
        )
        abbrevs.forEach { (abbr, num) ->
            val expected = "${if (num > 6) currentYear - 1 else currentYear}-${num.toString().padStart(2, '0')}-01"
            assertEquals(expected, regexParseDate("$abbr 1", today), "Failed for: $abbr")
        }
    }

    @Test
    fun `invalid day for month returns null`() {
        // April has 30 days; day 31 throws in LocalDate-of and the catch returns null.
        assertNull(regexParseDate("April 31", today))
    }

    @Test
    fun `the day may come first`() {
        assertEquals("2031-04-04", regexParseDate("4 April", today))
        assertEquals("2031-04-04", regexParseDate("the 4th of april", today))
        assertEquals("2025-04-04", regexParseDate("4 Apr 2025", today))
    }

    @Test
    fun `without a year it is the latest such day and that may be today`() {
        assertEquals("2031-06-15", regexParseDate("June 15", today))
        assertEquals("2030-06-16", regexParseDate("June 16", today))
        assertEquals("2030-12-25", regexParseDate("what did i wear on december 25", today))
    }

    @Test
    fun `last year and this year are read`() {
        assertEquals("2030-04-04", regexParseDate("what did i wear on 4 april last year", today))
        assertEquals("2030-04-04", regexParseDate("april 4th of last year", today))
        assertEquals("2031-04-04", regexParseDate("april 4 this year", today))
        assertNull(regexParseDate("april 4 two years ago", today))
        assertNull(regexParseDate("last year", today))
    }

    @Test
    fun `a date that is only part of what is said returns null`() {
        for (text in listOf(
            "two days before yesterday", "the week before yesterday", "the day after april 4", "before april 4", "between april 4 and april 8",
            "the day before 2026-04-04", "the friday before last", "a week and 3 days ago", "friday two weeks ago", "a month ago",
            "a day before the day before yesterday",
            "what did i wear a week and a day before yesterday", "a week, a day before yesterday",
            "what did i wear on the second day before yesterday", "one month plus a day before yesterday",
        )) {
            assertNull(regexParseDate(text, today), text)
        }
    }

    // ─── Relative days ────────────────────────────────────────────────────────

    @Test
    fun `days counted from today`() {
        assertEquals("2031-06-15", regexParseDate("what did I wear today?", today))
        assertEquals("2031-06-14", regexParseDate("yesterday", today))
        assertEquals("2031-06-13", regexParseDate("the day before yesterday", today))
        assertEquals("2031-06-12", regexParseDate("3 days ago", today))
        assertEquals("2031-06-13", regexParseDate("two days ago", today))
        assertEquals("2031-06-08", regexParseDate("a week ago", today))
    }

    @Test
    fun `a weekday is the latest one before today`() {
        // June 15, 2031 is a Sunday.
        assertEquals("2031-06-09", regexParseDate("last Monday", today))
        assertEquals("2031-06-13", regexParseDate("what did i wear on friday", today))
        assertEquals("2031-06-08", regexParseDate("sunday", today))
    }

    // ─── Unhandled patterns (must return null) ────────────────────────────────

    @Test
    fun `a month without a day returns null`() {
        assertNull(regexParseDate("what did i wear in april 2026", today))
        assertNull(regexParseDate("in april", today))
    }

    @Test
    fun `a weekday that isn't one past day returns null`() {
        assertNull(regexParseDate("next friday", today))
        assertNull(regexParseDate("every friday", today))
        assertNull(regexParseDate("fridays", today))
    }

    @Test
    fun `a date that reads two ways returns null`() {
        assertNull(regexParseDate("04/05/2026", today))
    }

    @Test
    fun `blank string returns null`() {
        assertNull(regexParseDate("", today))
    }

    @Test
    fun `unrelated input returns null`() {
        assertNull(regexParseDate("wear count", today))
    }
}
