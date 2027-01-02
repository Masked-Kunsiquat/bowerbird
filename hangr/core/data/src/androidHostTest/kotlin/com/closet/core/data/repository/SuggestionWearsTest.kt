package com.closet.core.data.repository

import com.closet.core.data.dao.NewOrExistingLog
import com.closet.core.data.time.AppClock
import com.closet.core.data.util.AppError
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import shared.base.result.DataResult
import shared.base.time.days

@OptIn(ExperimentalCoroutinesApi::class)
class SuggestionWearsTest {
    private val wearer: SuggestionWearer = mockk(relaxed = true) {
        coEvery { wear(any(), any()) } returns DataResult.Success(NewOrExistingLog(5, isNew = true))
        coEvery { undo(any()) } returns DataResult.Success(Unit)
    }
    private val clock = object : AppClock {
        var instant = Instant.parse("2031-06-15T22:30:00Z")
        override fun now() = instant
        override fun timeZone() = TimeZone.UTC
    }
    private val outfit = setOf(1L, 2L)
    private val today = LocalDate(2031, 6, 15)

    private fun TestScope.wears() = SuggestionWears(wearer, clock, TestScope(UnconfinedTestDispatcher(testScheduler)))

    @Test
    fun `an outfit is logged once, and undo takes it back`() = runTest {
        val wears = wears()
        wears.wear(outfit)
        wears.wear(setOf(2, 1))
        coVerify(exactly = 1) { wearer.wear(any(), any()) }
        assertEquals(mapOf(outfit to today), wears.worn.value)

        wears.undo(wears.results.first() as WearResult.Worn)
        coVerify { wearer.undo(5) }
        assertTrue(wears.worn.value.isEmpty())
    }

    @Test
    fun `leaving the screen while the forecast loads still logs the outfit`() = runTest {
        var logged = false
        coEvery { wearer.wear(any(), any()) } coAnswers {
            delay(2.seconds)
            logged = true
            DataResult.Success(NewOrExistingLog(5, isNew = true))
        }
        val screen = TestScope(UnconfinedTestDispatcher(testScheduler))
        SuggestionWears(wearer, clock, screen).wear(outfit)
        screen.cancel()
        testScheduler.advanceTimeBy(3.seconds)
        assertTrue(logged)
    }

    @Test
    fun `leaving the screen right after Undo still takes the outfit back`() = runTest {
        var undone = false
        coEvery { wearer.undo(5) } coAnswers {
            delay(1.seconds)
            undone = true
            DataResult.Success(Unit)
        }
        val screen = TestScope(UnconfinedTestDispatcher(testScheduler))
        SuggestionWears(wearer, clock, screen).undo(WearResult.Worn(outfit, today, 5))
        screen.cancel()
        testScheduler.advanceTimeBy(2.seconds)
        assertTrue(undone)
    }

    @Test
    fun `an undo that fails says so, and the outfit still counts as worn`() = runTest {
        coEvery { wearer.undo(any()) } returns DataResult.Error(AppError.DatabaseError.QueryError(IllegalStateException()))
        val wears = wears()
        wears.wear(outfit)
        wears.undo(wears.results.first() as WearResult.Worn)
        assertEquals(WearResult.Failed, wears.results.first())
        assertEquals(mapOf(outfit to today), wears.worn.value)
    }

    @Test
    fun `the next day the same outfit can be worn again`() = runTest {
        val wears = wears()
        wears.wear(outfit)
        clock.instant += 2.hours
        wears.wear(outfit)
        coVerify(exactly = 2) { wearer.wear(any(), any()) }
        assertEquals(mapOf(outfit to LocalDate(2031, 6, 16)), wears.worn.value)
    }

    @Test
    fun `an outfit tapped before midnight goes in that day's journal, whenever the forecast comes`() = runTest {
        val slow = CompletableDeferred<DataResult<NewOrExistingLog>>()
        coEvery { wearer.wear(any(), today) } coAnswers { slow.await() }
        val wears = wears()
        wears.wear(outfit)
        clock.instant += 2.hours
        wears.wear(outfit)
        coVerify(exactly = 1) { wearer.wear(listOf(1, 2), today) }
        coVerify(exactly = 1) { wearer.wear(listOf(1, 2), LocalDate(2031, 6, 16)) }

        // The first one failing leaves the new day's alone.
        slow.complete(DataResult.Error(AppError.Unexpected(IllegalStateException())))
        assertEquals(mapOf(outfit to LocalDate(2031, 6, 16)), wears.worn.value)
    }

    @Test
    fun `a forecast that comes after midnight still goes to the day of the tap`() = runTest {
        val logs = mockk<LogRepository> { coEvery { wearSuggestion(any(), any(), any()) } returns DataResult.Success(NewOrExistingLog(5, isNew = true)) }
        val weather = mockk<WeatherRepository> {
            coEvery { getForecast() } coAnswers {
                delay(2.seconds)
                clock.instant += 2.hours
                DataResult.Success(emptyList())
            }
        }
        val wears = SuggestionWears(SuggestionWearer(logs, weather), clock, TestScope(UnconfinedTestDispatcher(testScheduler)))
        wears.wear(outfit)
        assertEquals(WearResult.Worn(outfit, today, 5), wears.results.first())
        coVerify(exactly = 1) { logs.wearSuggestion(listOf(1, 2), today, any()) }
    }

    @Test
    fun `an outfit for another day is not worn today`() = runTest {
        val wears = wears()
        wears.wear(outfit, forDay = LocalDate(2031, 6, 16))
        coVerify(exactly = 0) { wearer.wear(any(), any()) }
        clock.instant += 2.hours
        wears.wear(outfit, forDay = LocalDate(2031, 6, 16))
        coVerify(exactly = 1) { wearer.wear(any(), any()) }
    }

    @Test
    fun `what happened while nobody watched is said once`() = runTest {
        val wears = wears()
        wears.wear(outfit)
        wears.wear(setOf(3))
        assertEquals(listOf(outfit, setOf(3L)), wears.results.take(2).toList().map { (it as WearResult.Worn).itemIds })
        val again = mutableListOf<WearResult>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { wears.results.collect { again += it } }
        assertTrue(again.isEmpty())
    }

    @Test
    fun `an outfit that was in the journal already has nothing to undo`() = runTest {
        coEvery { wearer.wear(any(), any()) } returns DataResult.Success(NewOrExistingLog(5, isNew = false))
        val wears = wears()
        wears.wear(outfit)
        wears.undo(wears.results.first() as WearResult.Worn)
        coVerify(exactly = 0) { wearer.undo(any()) }
    }

    @Test
    fun `an outfit that could not be logged can be tried again`() = runTest {
        coEvery { wearer.wear(any(), any()) } returns DataResult.Error(AppError.Unexpected(IllegalStateException()))
        val wears = wears()
        wears.wear(outfit)
        assertEquals(WearResult.Failed, wears.results.first())
        assertTrue(wears.worn.value.isEmpty())
    }

    @Test
    fun `the day changes at midnight`() = runTest {
        val start = Instant.parse("2031-06-15T23:58:30Z")
        val ticking = object : AppClock {
            override fun now() = start + testScheduler.currentTime.milliseconds
            override fun timeZone() = TimeZone.UTC
        }
        assertEquals(listOf(today, LocalDate(2031, 6, 16)), ticking.days().take(2).toList())
        assertEquals(90_000, currentTime)
    }
}
