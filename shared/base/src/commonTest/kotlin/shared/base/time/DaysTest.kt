package shared.base.time

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

class DaysTest {
    /** A clock that starts at [start] and moves with the test's own time. */
    private fun TestScope.movingClock(start: String, zone: () -> TimeZone) = object : AppClock {
        override fun now() = Instant.parse(start) + testScheduler.currentTime.milliseconds
        override fun timeZone() = zone()
    }

    /** The day is looked at again at least every minute, so a clock or zone jump shows while the screen stays open. */
    @Test fun theDayIsCheckedAtLeastEveryMinute() {
        val day = LocalDate(2026, 12, 3)
        assertEquals(1.minutes, untilDayCheck(day, Instant.parse("2026-12-03T10:00:00Z"), TimeZone.UTC))
        assertEquals(100.milliseconds, untilDayCheck(day, Instant.parse("2026-12-03T23:59:59.900Z"), TimeZone.UTC))
        // A moment before midnight still waits at least 50 ms, so the loop can't spin.
        assertEquals(50.milliseconds, untilDayCheck(day, Instant.parse("2026-12-03T23:59:59.999Z"), TimeZone.UTC))
    }

    /** The clock is read every minute, but the same day is not passed on again. */
    @Test fun aDayIsPassedOnOnce() = runTest {
        val clock = movingClock("2026-12-31T12:00:00Z") { TimeZone.UTC }
        assertEquals(listOf(LocalDate(2026, 12, 31), LocalDate(2027, 1, 1), LocalDate(2027, 1, 2)), clock.days().take(3).toList())
    }

    /** Midnight can come while the screen is still busy with the old day; the new one follows at once, not a minute later. */
    @Test fun aMidnightDuringASlowScreenIsNotMissed() = runTest {
        val clock = movingClock("2026-12-31T23:59:59.998Z") { TimeZone.UTC }
        val days = clock.days().onEach { delay(3.milliseconds) }.take(2).toList()
        assertEquals(listOf(LocalDate(2026, 12, 31), LocalDate(2027, 1, 1)), days)
        assertEquals(56, testScheduler.currentTime)
    }

    /** Midnight is the phone's own, not UTC's. */
    @Test fun midnightIsTheOneInThePhonesZone() = runTest {
        val clock = movingClock("2027-01-01T04:59:30Z") { TimeZone.of("America/New_York") }
        assertEquals(listOf(LocalDate(2026, 12, 31), LocalDate(2027, 1, 1)), clock.days().take(2).toList())
        assertEquals(30_000, testScheduler.currentTime)
    }

    /** Landing in another zone at midday shows its day within a minute. */
    @Test fun aNewZoneShowsWithinAMinute() = runTest {
        val clock = movingClock("2026-12-31T12:00:00Z") {
            if (testScheduler.currentTime < 90_000) TimeZone.UTC else TimeZone.of("Pacific/Kiritimati")
        }
        assertEquals(listOf(LocalDate(2026, 12, 31), LocalDate(2027, 1, 1)), clock.days().take(2).toList())
        assertEquals(120_000, testScheduler.currentTime)
    }

    /** A screen left open over midnight shows the new day. */
    @Test fun theNextDayComesAtMidnight() = runTest {
        val clock = movingClock("2026-12-31T23:59:30Z") { TimeZone.UTC }
        val days = clock.days().take(2).toList()
        assertEquals(listOf(LocalDate(2026, 12, 31), LocalDate(2027, 1, 1)), days)
        assertEquals(30_000, testScheduler.currentTime)
    }
}
