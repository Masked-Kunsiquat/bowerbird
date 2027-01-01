package com.closet.core.data.repository

import com.closet.core.data.TestDatabase
import com.closet.core.data.dao.NewOrExistingLog
import com.closet.core.data.model.ClothingItemEntity
import com.closet.core.data.model.DailyForecast
import com.closet.core.data.model.OutfitEntity
import com.closet.core.data.model.WeatherCondition
import com.closet.core.data.time.FixedAppClock
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import shared.base.result.DataResult

class LogRepositoryTest {
    private lateinit var testDb: TestDatabase

    @BeforeTest fun setUp() {
        testDb = TestDatabase()
    }

    @AfterTest fun tearDown() {
        testDb.close()
    }

    private fun repo(zone: TimeZone) = LogRepository(
        testDb.db.logDao(),
        FixedAppClock(Instant.parse("2026-01-15T07:30:00Z"), zone),
    )

    @Test fun wearOutfitTodayLogsTheClockDate() = runBlocking {
        val outfitId = testDb.db.outfitDao().insertOutfit(OutfitEntity(name = "Test"))
        val result = repo(TimeZoneContext.System.get("America/Los_Angeles")).wearOutfitToday(outfitId)
        assertTrue(result is DataResult.Success)
        assertEquals(1, testDb.db.logDao().getLogsByDate("2026-01-14").first().size)
        assertTrue(testDb.db.logDao().getLogsByDate("2026-01-15").first().isEmpty())
    }

    @Test fun wearItemsTodayLogsTheClockDate() = runBlocking {
        val itemId = testDb.db.clothingDao().insertClothingItem(ClothingItemEntity(name = "Tee"))
        val result = repo(TimeZoneContext.System.get("America/Los_Angeles")).wearItemsToday(listOf(itemId))
        assertTrue(result is DataResult.Success)
        // 07:30 UTC on Jan 15 is 23:30 on Jan 14 in Los Angeles.
        val dates = testDb.db.logDao().getLogsForItem(itemId).first().map { it.date }
        assertEquals(listOf("2026-01-14"), dates)
        assertTrue(testDb.db.logDao().getLogsByDate("2026-01-15").first().isEmpty())
    }

    private suspend fun item(name: String) = testDb.db.clothingDao().insertClothingItem(ClothingItemEntity(name = name))

    private suspend fun LogRepository.wearSuggestion(vararg ids: Long, forecast: List<DailyForecast> = emptyList()): NewOrExistingLog {
        val result = wearSuggestion(ids.toList(), LocalDate(2026, 1, 15), forecast)
        assertTrue(result is DataResult.Success)
        return result.data
    }

    @Test fun aDaysPiecesAreTheOnesWornThatDay() = runBlocking {
        val repo = repo(TimeZone.UTC)
        val (tee, jeans) = listOf(item("Tee"), item("Jeans"))
        repo.wearSuggestion(jeans, tee)
        repo.wearItemsToday(listOf(tee))
        val (outfit, single) = repo.getLogsByDate("2026-01-15").first().sortedBy { it.id }
        assertEquals(
            listOf(outfit.id to "Jeans", outfit.id to "Tee", single.id to "Tee"),
            repo.getLogPiecesByDate("2026-01-15").first().map { it.logId to it.name },
        )
        assertTrue(repo.getLogPiecesByDate("2026-01-14").first().isEmpty())
    }

    @Test fun aWornSuggestionIsItsOwnEntryWithTheDaysWeather() = runBlocking {
        val repo = repo(TimeZone.UTC)
        val (tee, jeans, shirt) = listOf(item("Tee"), item("Jeans"), item("Shirt"))
        val day = DailyForecast(LocalDate(2026, 1, 15), -2.0, 4.5, WeatherCondition.Snowy, 1.5, 20.0, null, null)
        val other = day.copy(date = LocalDate(2026, 1, 16), tempLow = 9.0)
        repo.wearItemsToday(listOf(shirt))
        repo.wearSuggestion(tee, jeans, forecast = listOf(other, day))
        repo.wearSuggestion(shirt, jeans)
        repo.wearItemsToday(listOf(tee))

        val logs = repo.getLogsByDate("2026-01-15").first()
        // The two outfits stay apart, and single items worn share their own entry, never an outfit's.
        assertEquals(
            listOf(null to setOf(shirt, tee), "Suggested outfit" to setOf(tee, jeans), "Suggested outfit" to setOf(shirt, jeans)),
            logs.sortedBy { it.id }.map { it.outfitName to testDb.db.logDao().getItemIdsForLog(it.id).toSet() },
        )
        val worn = logs.sortedBy { it.id }[1]
        assertEquals(listOf(-2.0, 4.5, 1.5, 20.0), listOf(worn.temperatureLow, worn.temperatureHigh, worn.precipitationMm, worn.windSpeedKmh))
        assertEquals(WeatherCondition.Snowy, worn.weatherCondition?.let(WeatherCondition::fromString))
        assertTrue(testDb.db.outfitDao().getAllOutfitsWithItems().first().isEmpty())
    }

    @Test fun editingALogKeepsItsMeasuredWeather() = runBlocking {
        val repo = repo(TimeZone.UTC)
        val day = DailyForecast(LocalDate(2026, 1, 15), -2.0, 4.5, WeatherCondition.Snowy, 1.5, 20.0, null, null)
        repo.wearSuggestion(item("Tee"), item("Jeans"), forecast = listOf(day))
        val before = repo.getLogsByDate("2026-01-15").first().single()

        repo.updateNotesAndCondition(before.id, "Cold feet", WeatherCondition.Cloudy)

        val after = repo.getLogsByDate("2026-01-15").first().single()
        assertEquals(before.copy(notes = "Cold feet", weatherCondition = after.weatherCondition), after)
        assertEquals(WeatherCondition.Cloudy, after.weatherCondition?.let(WeatherCondition::fromString))
    }

    @Test fun aSuggestionTappedBeforeMidnightIsThatDaysEntryWithThatDaysWeather() = runBlocking {
        val repo = repo(TimeZone.UTC) // Its clock says January 15 already.
        val tapped = LocalDate(2026, 1, 14)
        val before = DailyForecast(tapped, -2.0, 4.5, WeatherCondition.Snowy, 1.5, 20.0, null, null)
        val after = before.copy(date = LocalDate(2026, 1, 15), tempLow = 9.0)
        assertTrue(repo.wearSuggestion(listOf(item("Tee"), item("Jeans")), tapped, listOf(after, before)) is DataResult.Success)
        assertEquals(-2.0, repo.getLogsByDate("2026-01-14").first().single().temperatureLow)
        assertTrue(repo.getLogsByDate("2026-01-15").first().isEmpty())
    }

    @Test fun theSameSuggestionWornTwiceCountsOnceAndCanBeUndone() = runBlocking {
        val repo = repo(TimeZone.UTC)
        val (tee, jeans) = listOf(item("Tee"), item("Jeans"))
        val first = repo.wearSuggestion(tee, jeans)
        assertEquals(NewOrExistingLog(first.id, isNew = false), repo.wearSuggestion(jeans, tee))
        repo.deleteLog(first.id)
        assertTrue(repo.getLogsByDate("2026-01-15").first().isEmpty())
        assertTrue(repo.wearSuggestion(tee, jeans).isNew)
    }
}
