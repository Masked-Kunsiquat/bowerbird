package com.closet.core.data.time

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * The source of "now" and "today" for the app. Production code reads time through this so tests
 * can pin it with [FixedAppClock]. Both the instant and the zone are read per call, so a device
 * time-zone change is picked up without a restart.
 */
interface AppClock {
    fun now(): Instant
    fun timeZone(): TimeZone
    fun today(): LocalDate = now().toLocalDateTime(timeZone()).date
}

/** The real clock: the system time and the device's current time zone. */
object SystemAppClock : AppClock {
    override fun now(): Instant = Clock.System.now()
    override fun timeZone(): TimeZone = TimeZoneContext.System.currentTimeZone()
}

/** A clock frozen at [instant] in [zone], for tests. */
class FixedAppClock(
    private val instant: Instant,
    private val zone: TimeZone = TimeZone.UTC,
) : AppClock {
    override fun now(): Instant = instant
    override fun timeZone(): TimeZone = zone
}

/** Today, for a screen that stays open: read again at midnight, and every minute in case the clock or the zone changes. */
fun AppClock.days(): Flow<LocalDate> = flow {
    while (true) {
        val today = today()
        emit(today)
        val midnight = today.plus(1, DateTimeUnit.DAY).atStartOfDayIn(timeZone())
        delay((midnight - now()).coerceIn(1.seconds, 1.minutes))
    }
}.distinctUntilChanged()
