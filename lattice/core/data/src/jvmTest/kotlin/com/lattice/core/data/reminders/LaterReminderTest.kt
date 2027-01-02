package com.lattice.core.data.reminders

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val NINE = 21 * 60

class LaterReminderTest {
    private fun days(n: Int, minute: Int) = List(n) { minute + it % 3 }

    @Test fun itGoesALittlePastTheUsualTimeOnTheHalfHour() {
        assertEquals(LaterReminder(usual = NINE + 70, now = NINE, suggested = NINE + 90), laterReminder(days(12, NINE + 69), NINE))
        // At 22:16 there is no quarter of an hour left before half past.
        assertEquals(23 * 60, laterReminder(List(12) { NINE + 76 }, NINE)?.suggested)
    }

    @Test fun anEarlierTimeIsNeverSuggested() {
        assertNull(laterReminder(days(20, 8 * 60), NINE))
        assertNull(laterReminder(days(20, 20 * 60), NINE))
    }

    /** Somebody who writes when the reminder comes would otherwise be sent later and later. */
    @Test fun writingSoonAfterTheReminderChangesNothing() {
        assertNull(laterReminder(List(20) { NINE + 44 }, NINE))
        assertEquals(NINE + 60, laterReminder(List(20) { NINE + 45 }, NINE)?.suggested)
    }

    @Test fun tenDaysAreNeeded() {
        assertNull(laterReminder(List(9) { NINE + 70 }, NINE))
        assertEquals(NINE + 90, laterReminder(List(10) { NINE + 70 }, NINE)?.suggested)
    }

    @Test fun timesAllOverTheDayAreNoUsualTime() {
        assertNull(laterReminder(List(12) { 9 * 60 + it * 70 }, 10 * 60))
        // A few odd days don't hide it, wherever they fall.
        assertEquals(NINE + 90, laterReminder(List(5) { NINE + 70 } + List(4) { 8 * 60 } + List(4) { NINE + 70 }, NINE)?.suggested)
    }

    @Test fun nothingIsSuggestedNextToMidnight() {
        assertEquals(23 * 60 + 30, laterReminder(List(12) { 23 * 60 + 15 }, NINE)?.suggested)
        assertNull(laterReminder(List(12) { 23 * 60 + 16 }, NINE))
    }
}
