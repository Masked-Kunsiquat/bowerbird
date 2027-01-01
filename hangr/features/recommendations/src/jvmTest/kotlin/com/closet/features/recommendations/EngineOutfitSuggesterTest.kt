package com.closet.features.recommendations

import com.closet.core.data.ai.OutfitMiss
import com.closet.core.data.ai.OutfitReason
import com.closet.core.data.ai.OutfitRequest
import com.closet.core.data.ai.OutfitWeather
import com.closet.core.data.ai.SaidWeather
import com.closet.core.data.dao.CandidateItem
import com.closet.core.data.dao.ItemOccasionName
import com.closet.core.data.model.DailyForecast
import com.closet.core.data.model.OccasionEntity
import com.closet.core.data.model.TemperatureUnit
import com.closet.core.data.model.WeatherCondition
import com.closet.core.data.repository.LookupRepository
import com.closet.core.data.repository.RecommendationRepository
import com.closet.core.data.repository.WeatherPreferencesRepository
import com.closet.core.data.repository.WeatherRepository
import com.closet.core.data.util.AppError
import com.closet.features.recommendations.engine.OutfitRecommendationEngine
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import shared.base.result.DataResult

@OptIn(ExperimentalCoroutinesApi::class)
class EngineOutfitSuggesterTest {
    private val monday = LocalDate(2026, 12, 28)

    private fun candidate(id: Long, role: String, clean: Boolean = true) = CandidateItem(
        id = id,
        name = "Item $id",
        imagePath = null,
        categoryId = null,
        subcategoryId = id,
        outfitRole = role,
        warmthLayer = null,
        washStatus = if (clean) "Clean" else "Dirty",
    )

    private val wardrobe = listOf(candidate(1, "Top"), candidate(2, "Top"), candidate(3, "Bottom"), candidate(4, "Footwear"))

    private fun suggester(
        clothes: List<CandidateItem> = wardrobe,
        forecast: DataResult<List<DailyForecast>> = DataResult.Success(
            listOf(
                DailyForecast(monday, 3.0, 8.0, WeatherCondition.entries.first(), precipitationMm = 4.0, windSpeedKmh = 10.0, uvIndex = null, humidity = null),
            ),
        ),
    ): EngineOutfitSuggester {
        val repo = mockk<RecommendationRepository>()
        coEvery { repo.getCandidates() } returns DataResult.Success(clothes)
        coEvery { repo.getTempPercentiles(any()) } returns DataResult.Success(emptyList())
        coEvery { repo.getRainSuitability(any()) } returns DataResult.Success(emptyList())
        coEvery { repo.getWindSuitability(any()) } returns DataResult.Success(emptyList())
        coEvery { repo.getLastWornDates(any()) } returns DataResult.Success(emptyList())
        coEvery { repo.getItemColorFamilies(any()) } returns DataResult.Success(emptyList())
        coEvery { repo.getItemPatternNames(any()) } returns DataResult.Success(emptyList())
        coEvery { repo.getCoWearPairs(any()) } returns DataResult.Success(emptyList())
        coEvery { repo.getItemLogCounts(any()) } returns DataResult.Success(emptyList())
        coEvery { repo.getTotalLogCount() } returns DataResult.Success(0)
        coEvery { repo.getSavedOutfitPairs(any()) } returns DataResult.Success(emptyList())
        coEvery { repo.getSavedItemCounts(any()) } returns DataResult.Success(emptyList())
        coEvery { repo.getSavedOutfitCount() } returns DataResult.Success(0)
        // Everything but the first top is for work.
        coEvery { repo.getItemOccasionNames(any()) } returns DataResult.Success(
            clothes.map { if (it.id == 1L) ItemOccasionName(1, "Casual", 1) else ItemOccasionName(it.id, "Work/Business", 2) },
        )
        coEvery { repo.getItemSubcategoryNames(any()) } returns DataResult.Success(mapOf(4L to "Oxfords"))
        coEvery { repo.getOccasionName(2) } returns DataResult.Success("Work/Business")
        coEvery { repo.getItemSeasonNames(any()) } returns DataResult.Success(emptyList())
        coEvery { repo.getItemColorHexes(any()) } returns DataResult.Success(emptyList())
        coEvery { repo.getItemEmbeddings(any(), any()) } returns DataResult.Success(emptyMap())
        coEvery { repo.getItemEmbeddings(any()) } returns DataResult.Success(emptyMap())
        coEvery { repo.getSubcategoryCoWearPairs() } returns DataResult.Success(emptyList())
        coEvery { repo.getSubcategorySavedOutfitPairs() } returns DataResult.Success(emptyList())
        coEvery { repo.getSubcategoryLogCounts() } returns DataResult.Success(emptyList())
        coEvery { repo.getSubcategorySavedItemCounts() } returns DataResult.Success(emptyList())
        coEvery { repo.getItemMaterialNames(any()) } returns DataResult.Success(emptyMap())
        return EngineOutfitSuggester(
            repo,
            OutfitRecommendationEngine(),
            mockk<WeatherRepository> { coEvery { getForecast() } returns forecast },
            mockk<LookupRepository> { every { getOccasions() } returns flowOf(listOf(OccasionEntity(1, "Casual"), OccasionEntity(2, "Work/Business"))) },
            mockk<WeatherPreferencesRepository> { every { getTemperatureUnit() } returns flowOf(TemperatureUnit.Celsius) },
            UnconfinedTestDispatcher(),
        )
    }

    @Test
    fun `the outfit is for the occasion and the forecast of that day`() = runTest {
        val outfit = suggester().suggest(OutfitRequest(monday, "Work/Business"))
        assertTrue(2L in outfit.itemIds && 3L in outfit.itemIds, "${outfit.itemIds}")
        assertEquals(OutfitWeather(3.0, 8.0, isRaining = true), outfit.weather)
        assertEquals(listOf<OutfitReason>(OutfitReason.MadeFor("Work/Business")), outfit.reasons)
    }

    @Test
    fun `what is said counts over the forecast`() = runTest {
        val hot = suggester().suggest(OutfitRequest(monday, said = SaidWeather(22.0, 31.0)))
        assertEquals(OutfitWeather(22.0, 31.0), hot.weather)
        val windy = suggester().suggest(OutfitRequest(monday, said = SaidWeather(isWindy = true)))
        assertEquals(OutfitWeather(3.0, 8.0, isRaining = true, isWindy = true), windy.weather)
    }

    @Test
    fun `a rainy forecast without an amount is rain`() = runTest {
        fun day(condition: WeatherCondition, mm: Double?) =
            DailyForecast(monday, 3.0, 8.0, condition, precipitationMm = mm, windSpeedKmh = 10.0, uvIndex = null, humidity = null)
        for ((day, rain) in listOf(
            day(WeatherCondition.Rainy, null) to true,
            day(WeatherCondition.Rainy, 0.5) to false,
            day(WeatherCondition.Sunny, null) to false,
        )) {
            assertEquals(rain, suggester(forecast = DataResult.Success(listOf(day))).suggest(OutfitRequest(monday)).weather?.isRaining, "$day")
        }
    }

    @Test
    fun `without a forecast it guesses only when rain or wind was asked for`() = runTest {
        val none = suggester(forecast = DataResult.Error(AppError.Unexpected(IllegalStateException())))
        assertEquals(null, none.suggest(OutfitRequest(monday)).weather)
        assertEquals(
            OutfitWeather(10.0, 16.0, isRaining = true, guessed = true),
            none.suggest(OutfitRequest(monday, said = SaidWeather(isRaining = true))).weather,
        )
        assertEquals(null, suggester().suggest(OutfitRequest(LocalDate(2027, 1, 1))).weather)
    }

    @Test
    fun `an outfit around a piece always has it`() = runTest {
        val closet = wardrobe + listOf(
            candidate(5, "Bottom"),
            candidate(6, "OnePiece"),
            candidate(7, "Outerwear"),
            candidate(8, "Accessory"),
            candidate(9, "Other"),
            candidate(10, "Bottom", clean = false),
            candidate(11, "Footwear"),
        )
        val suggester = suggester(closet)
        for (id in listOf(1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L, 9L, 11L)) {
            for (said in listOf(null, SaidWeather(22.0, 31.0), SaidWeather(-4.0, 1.0))) {
                val outfit = suggester.suggest(OutfitRequest(monday, said = said, pieces = setOf(id))).itemIds
                val roles = closet.filter { it.id in outfit }.groupingBy { it.outfitRole }.eachCount()
                assertTrue(id in outfit, "$id with $said: $outfit")
                assertEquals(outfit.toSet().size, outfit.size)
                assertTrue(if ("OnePiece" in roles) "Top" !in roles && "Bottom" !in roles else roles["Bottom"] == 1, "$id with $said: $outfit")
                assertTrue((roles["Footwear"] ?: 0) <= 1 && (roles["Outerwear"] ?: 0) <= 1, "$id with $said: $outfit")
            }
        }
        // A piece the engine wouldn't pick for the day doesn't make everything else wrong.
        val shoes = suggester.suggest(OutfitRequest(monday, "Work/Business", pieces = setOf(4)))
        assertEquals(emptyList(), shoes.misses)
        val casual = suggester.suggest(OutfitRequest(monday, "Work/Business", pieces = setOf(1)))
        assertEquals(listOf(OutfitMiss.OCCASION), casual.misses)
        // One of several, and never the one in the wash.
        assertEquals(1, suggester.suggest(OutfitRequest(monday, pieces = setOf(3, 5, 10))).itemIds.count { it in setOf(3L, 5L) })
        assertEquals(emptyList(), suggester.suggest(OutfitRequest(monday, pieces = setOf(10))).itemIds)
    }

    @Test
    fun `it says what clean clothes cannot do`() = runTest {
        val casualOnly = wardrobe.map { if (it.id == 2L) it.copy(washStatus = "Dirty") else it }
        assertEquals(listOf(OutfitMiss.OCCASION), suggester(casualOnly).suggest(OutfitRequest(monday, "Work/Business")).misses)
        // Shoes for one outfit only: the page can't have them on every outfit, this one has.
        val withShoes = suggester().suggest(OutfitRequest(monday))
        assertTrue(4L in withShoes.itemIds && withShoes.misses.isEmpty(), "$withShoes")
        assertEquals(emptyList(), suggester(listOf(candidate(1, "Top"), candidate(3, "Bottom", clean = false))).suggest(OutfitRequest(monday)).itemIds)
        assertEquals(emptyList(), suggester(emptyList()).suggest(OutfitRequest(monday)).itemIds)
    }
}
