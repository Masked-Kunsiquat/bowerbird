package shared.base.time

import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus

/**
 * Today, for a screen that shows it while it stays open: at once, then at each midnight and at least
 * every minute ([untilDayCheck]). Only a new day is passed on.
 */
fun AppClock.days(): Flow<LocalDate> = flow {
    while (true) {
        val day = today()
        emit(day)
        // Counted from the day passed on: midnight can come while the screen is still busy with it.
        delay(untilDayCheck(day, now(), timeZone()))
    }
}.distinctUntilChanged()

/**
 * How long [days] sleeps from [now], after passing on [day]: until that day ends in [zone], at most a
 * minute (so a clock or zone change shows while the screen stays open) and at least 50 ms (so it
 * can't spin).
 */
internal fun untilDayCheck(day: LocalDate, now: Instant, zone: TimeZone): Duration {
    val midnight = day.plus(1, DateTimeUnit.DAY).atStartOfDayIn(zone)
    return (midnight - now).coerceIn(50.milliseconds, 1.minutes)
}
