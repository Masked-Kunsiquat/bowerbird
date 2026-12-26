package com.lattice.core.data.time

import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn

/**
 * The years an entry can be dated in: the date picker offers these, and an import refuses any other
 * (#237). Some screens walk the calendar from the first entry on, so a damaged file must not start it
 * in the year -900000. The two have to agree: the app must be able to read every backup it writes.
 */
val ENTRY_YEARS: IntRange = 1900..2100

/** Whether this is a moment in [ENTRY_YEARS], in any time zone. */
internal fun Long.isEntryMillis(): Boolean = this in entryMillis

private val entryMillis: LongRange = run {
    fun start(year: Int): Instant = LocalDate(year, 1, 1).atStartOfDayIn(TimeZone.UTC)
    (start(ENTRY_YEARS.first) - 1.days).toEpochMilliseconds()..(start(ENTRY_YEARS.last + 1) + 1.days).toEpochMilliseconds()
}
