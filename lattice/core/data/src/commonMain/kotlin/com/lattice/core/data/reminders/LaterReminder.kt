package com.lattice.core.data.reminders

import kotlin.math.abs

/**
 * The check-in reminder comes before the time somebody usually writes, so it nudges them on days they would have written anyway
 * (#63). All are minutes of the day: they usually write around [usual], the reminder comes at [now], and [suggested] is a better time.
 */
data class LaterReminder(val usual: Int, val now: Int, val suggested: Int)

/** How many days back the usual time is looked for. */
internal const val USUAL_DAYS = 28

private const val FEWEST_DAYS = 10

/** Closer to the reminder than this, the reminder itself may be why they wrote then. */
private const val CLEARLY_AFTER = 45

/** At least half of the days lie this close to the usual time, or there is none. */
private const val AROUND = 60
private const val ROOM = 15
private const val HALF_HOUR = 30

/** A reminder set later than this would often come after midnight, when it is another day's. */
private const val LATEST = 23 * 60 + 30

/**
 * A later time for the reminder at [reminder], from the minute of the first entry of each day ([firstEntries]), or null while the
 * time it has is fine or too little is known. Never an earlier one: the reminder is quiet on a day that has an entry, so one that
 * comes after the usual time is doing its job.
 */
internal fun laterReminder(firstEntries: List<Int>, reminder: Int): LaterReminder? {
    if (firstEntries.size < FEWEST_DAYS) return null
    val sorted = firstEntries.sorted()
    val usual = (sorted[(sorted.size - 1) / 2] + sorted[sorted.size / 2]) / 2
    if (usual - reminder < CLEARLY_AFTER) return null
    if (sorted.count { abs(it - usual) <= AROUND } * 2 < sorted.size) return null
    val suggested = (usual + ROOM + HALF_HOUR - 1) / HALF_HOUR * HALF_HOUR
    if (suggested > LATEST) return null
    return LaterReminder(usual = (usual + 2) / 5 * 5, now = reminder, suggested = suggested)
}
