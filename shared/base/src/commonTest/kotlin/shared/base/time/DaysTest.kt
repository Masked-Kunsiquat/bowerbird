package shared.base.time

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

class DaysTest {
    /** The day is looked at again at least every minute, so a clock or zone jump shows while the screen stays open. */
    @Test fun theDayIsCheckedAtLeastEveryMinute() {
        assertEquals(1.minutes, untilDayCheck(Instant.parse("2026-12-03T10:00:00Z"), TimeZone.UTC))
        assertEquals(100.milliseconds, untilDayCheck(Instant.parse("2026-12-03T23:59:59.900Z"), TimeZone.UTC))
        // A moment before midnight still waits at least 50 ms, so the loop can't spin.
        assertEquals(50.milliseconds, untilDayCheck(Instant.parse("2026-12-03T23:59:59.999Z"), TimeZone.UTC))
    }

    /** The clock is read every minute, but the same day is not passed on again. */
    @Test fun aDayIsPassedOnOnce() = runTest {
        val start = Instant.parse("2026-12-31T12:00:00Z")
        val clock = object : AppClock {
            override fun now() = start + testScheduler.currentTime.milliseconds
            override fun timeZone() = TimeZone.UTC
        }
        assertEquals(listOf(LocalDate(2026, 12, 31), LocalDate(2027, 1, 1), LocalDate(2027, 1, 2)), clock.days().take(3).toList())
    }

    /** A screen left open over midnight shows the new day. */
    @Test fun theNextDayComesAtMidnight() = runTest {
        val start = Instant.parse("2026-12-31T23:59:30Z")
        val clock = object : AppClock {
            override fun now() = start + testScheduler.currentTime.milliseconds
            override fun timeZone() = TimeZone.UTC
        }
        val days = clock.days().take(2).toList()
        assertEquals(listOf(LocalDate(2026, 12, 31), LocalDate(2027, 1, 1)), days)
        assertEquals(30_000, testScheduler.currentTime)
    }
}
