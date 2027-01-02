package com.lattice.core.sample

import com.lattice.core.data.db.testing.inMemoryLatticeDatabase
import com.lattice.core.data.repository.JournalRepository
import com.lattice.core.data.testing.InMemoryPhotoStore
import com.lattice.core.data.time.FixedAppClock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus

class PeopleReplayTest {
    private val start = LocalDate(2026, 3, 2)

    private fun entry(day: Int, vararg with: Long, mentioned: Set<Long> = emptySet(), hour: Int = 12): ReplayEntry {
        val date = start.plus(DatePeriod(days = day))
        return ReplayEntry(date.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds() + hour * 3_600_000L, date, with.toSet(), mentioned)
    }

    private fun ReplayResult.rule(name: String) = rules.single { it.rule == name }

    @Test fun aFirstTimeAndSomeoneInTheTextAreNotAskedFor() {
        val r = replayPeople(listOf(entry(0, 1), entry(1, 1, mentioned = setOf(1)), entry(2, 1, 2)))
        assertEquals(listOf(1, 2, 1), listOf(r.asked, r.firstTimes, r.linked))
        assertEquals(1, r.rule("last seen (today)").found)
    }

    /** Someone seen most days, then three others once each: last seen first has pushed the usual person out. */
    @Test fun theFadeKeepsAUsualPersonThatLastSeenPushesOut() {
        val r = replayPeople((0..9).map { entry(it, 1) } + listOf(entry(10, 2), entry(11, 3), entry(12, 4), entry(13, 1)))
        val today = r.rule("last seen (today)")
        val fade = r.rule("fade 14 days")
        assertEquals(today.found + 1, fade.found)
        assertEquals(listOf(1, 0), listOf(fade.better, fade.worse))
        assertEquals(listOf(0, 0), listOf(today.better, today.worse))
    }

    /** Four people once each, the oldest now mentioned this morning: only that rule brings them up. */
    @Test fun aMentionEarlierTheSameDayCountsOnlyThatDay() {
        val before = listOf(entry(0, 1), entry(1, 2), entry(2, 3), entry(3, 4))
        fun found(
            mentionDay: Int,
        ) = replayPeople(before + entry(mentionDay, mentioned = setOf(1), hour = 8) + entry(5, 1, hour = 20)).rule("fade 14 + mentioned today").found
        assertEquals(1, found(5))
        assertEquals(0, found(4))
    }

    /** An entry is judged on what came before it, never on itself or on what was added to the list out of order. */
    @Test fun theOrderOfTheRowsDoesNotMatter() {
        val entries = (0..40).map { entry(it, (it % 5).toLong(), (it % 7).toLong()) }
        assertEquals(replayPeople(entries), replayPeople(entries.shuffled(kotlin.random.Random(3))))
    }

    @Test fun itReadsAWholeJournal() = runBlocking {
        val db = inMemoryLatticeDatabase()
        val now = Instant.parse("2026-12-11T06:00:00Z")
        val zone = TimeZoneContext.System.get("America/Chicago")
        try {
            seedSampleData(db, InMemoryPhotoStore(), now, zone, image = {
                byteArrayOf(1)
            })
            val r = replayPeople(JournalRepository(db, FixedAppClock(now, zone), InMemoryPhotoStore()))
            assertTrue(r.asked > 0)
            assertTrue(r.rules.all { it.found in 0..r.asked && it.found - r.rules[0].found == it.better - it.worse })
        } finally {
            db.close()
        }
    }
}
