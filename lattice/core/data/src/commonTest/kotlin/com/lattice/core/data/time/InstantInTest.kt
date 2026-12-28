package com.lattice.core.data.time

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZoneContext

class InstantInTest {
    private val newYork = TimeZoneContext.System.get("America/New_York")

    @Test fun anOrdinaryTime() = assertEquals(Instant.parse("2026-07-01T16:30:00Z"), LocalDateTime(2026, 7, 1, 12, 30).instantIn(newYork))

    /** On March 8, 2026 the clocks go from 2:00 to 3:00. */
    @Test fun aTimeTheClocksSkipIsAnHourLater() =
        assertEquals(LocalDateTime(2026, 3, 8, 3, 30).instantIn(newYork), LocalDateTime(2026, 3, 8, 2, 30).instantIn(newYork))

    /** On November 1, 2026 the clocks go from 2:00 back to 1:00, so 1:30 comes at 5:30 and at 6:30 UTC. */
    @Test fun aTimeTheClocksShowTwiceIsTheFirst() =
        assertEquals(Instant.parse("2026-11-01T05:30:00Z"), LocalDateTime(2026, 11, 1, 1, 30).instantIn(newYork))
}
