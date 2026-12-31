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
import kotlinx.datetime.toLocalDateTime

/**
 * Today, for a screen that shows it while it stays open: at once, then at each midnight and at least
 * every minute ([untilDayCheck]). Only a new day is passed on.
 */
fun AppClock.days(): Flow<LocalDate> = flow {
    while (true) {
        emit(today())
        delay(untilDayCheck(now(), timeZone()))
    }
}.distinctUntilChanged()

/**
 * How long [days] sleeps from [now]: until the next midnight in [zone], at most a
 * minute (so a clock or zone change shows while the screen stays open) and at least 50 ms (so it
 * can't spin).
 */
internal fun untilDayCheck(now: Instant, zone: TimeZone): Duration {
    val midnight = now.toLocalDateTime(zone).date.plus(1, DateTimeUnit.DAY).atStartOfDayIn(zone)
    return (midnight - now).coerceIn(50.milliseconds, 1.minutes)
}
