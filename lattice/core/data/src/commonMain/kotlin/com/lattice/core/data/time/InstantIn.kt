package com.lattice.core.data.time

import kotlin.time.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.toInstant

/**
 * When the clocks in [zone] show this. A time they show twice, because they go back, is the first of the
 * two; a time they skip is as much later as they jump (2:30 becomes 3:30).
 */
fun LocalDateTime.instantIn(zone: TimeZone): Instant = toInstant(zone, TransitionHandler.USE_OFFSET_BEFORE)
