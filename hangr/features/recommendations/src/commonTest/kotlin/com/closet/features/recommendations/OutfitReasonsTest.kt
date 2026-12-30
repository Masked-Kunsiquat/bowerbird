package com.closet.features.recommendations

import com.closet.core.data.ai.OutfitReason
import com.closet.core.data.dao.ItemLastWorn
import com.closet.core.data.model.TemperatureUnit
import com.closet.core.data.weather.WarmthLevel
import com.closet.features.recommendations.engine.CoWearStats
import com.closet.features.recommendations.engine.EngineInput
import com.closet.features.recommendations.engine.EngineItem
import com.closet.features.recommendations.engine.EngineOccasion
import com.closet.features.recommendations.engine.EngineWeather
import com.closet.features.recommendations.engine.OutfitRecommendationEngine
import com.closet.features.recommendations.model.outfitReasons
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.datetime.LocalDate

class OutfitReasonsTest {
    private fun item(id: Long, role: String, warmth: WarmthLevel = WarmthLevel.NONE, rain: Boolean = false, vararg occasions: Long) = EngineItem(
        id = id, name = "Item $id", imagePath = null, categoryId = null, subcategoryId = id, outfitRole = role, warmthLayer = null,
        colorFamilies = emptySet(), isPatternSolid = true, warmthLevel = warmth, rainReady = rain, occasionIds = occasions.toSet(),
    )

    private val sweater = item(1, "Top", WarmthLevel.MEDIUM)
    private val jeans = item(2, "Bottom")
    private val shoes = item(3, "Footwear")
    private val coat = item(4, "Outerwear", WarmthLevel.HEAVY)
    private val raincoat = item(5, "Outerwear", WarmthLevel.HEAVY, rain = true)
    private val tee = item(6, "Top")

    private fun reasons(
        vararg items: EngineItem,
        weather: EngineWeather? = null,
        worn: Map<Pair<Long, Long>, Int> = emptyMap(),
        lastWorn: Map<Long, String> = emptyMap(),
        occasion: EngineOccasion? = null,
        unit: TemperatureUnit = TemperatureUnit.Celsius,
        timesWorn: Map<Long, Double> = (1L..4L).associateWith { 9.0 },
    ) = outfitReasons(
        items.toList(),
        EngineInput(
            candidates = (listOf(sweater, jeans, shoes, coat, raincoat, tee) + items).distinctBy { it.id },
            tempPercentiles = emptyMap(), rainSuitability = emptyMap(), windSuitability = emptyMap(),
            lastWornDates = lastWorn.mapValues { (id, date) -> ItemLastWorn(id, date) },
            weather = weather, today = LocalDate(2026, 12, 28), occasion = occasion, wornPairs = worn,
            coWear = CoWearStats(worn.mapValues { it.value.toDouble() }, timesWorn, total = 100.0),
        ),
        OutfitRecommendationEngine(),
        unit,
    )

    @Test
    fun warmEnoughIsSaidOnlyWhenItIs() {
        val cold = EngineWeather(-4.0, 3.0, isRaining = false, isWindy = false)
        assertEquals(listOf<OutfitReason>(OutfitReason.WarmEnough(-4, TemperatureUnit.Celsius)), reasons(sweater, jeans, shoes, coat, weather = cold))
        assertEquals(
            listOf<OutfitReason>(OutfitReason.WarmEnough(25, TemperatureUnit.Fahrenheit)),
            reasons(sweater, jeans, shoes, coat, weather = cold, unit = TemperatureUnit.Fahrenheit),
        )
        assertEquals(emptyList(), reasons(tee, jeans, shoes, weather = cold))
        assertEquals(emptyList(), reasons(sweater, jeans, shoes, coat))
    }

    @Test
    fun rainCountsWithRainGearOnly() {
        val wet = EngineWeather(2.0, 6.0, isRaining = true, isWindy = false)
        assertEquals(OutfitReason.ForRain, reasons(sweater, jeans, shoes, raincoat, weather = wet).firstOrNull())
        assertEquals(false, OutfitReason.ForRain in reasons(sweater, jeans, shoes, coat, weather = wet))
    }

    @Test
    fun oftenWornTogetherNeedsEveryPair() {
        val often = mapOf((1L to 2L) to 3, (1L to 3L) to 4, (2L to 3L) to 9)
        assertEquals(listOf<OutfitReason>(OutfitReason.OftenWornTogether), reasons(shoes, sweater, jeans, worn = often))
        assertEquals(emptyList(), reasons(shoes, sweater, jeans, worn = often + ((1L to 3L) to 2)))
        assertEquals(emptyList(), reasons(shoes, sweater, jeans, coat, worn = often))
    }

    @Test
    fun oftenWornTogetherIsNoReasonWhenItCountedAgainstTheOutfit() {
        // Worn 50 times each in 100 days, and only 3 times together: less than chance.
        val often = mapOf((1L to 2L) to 3)
        assertEquals(listOf<OutfitReason>(OutfitReason.OftenWornTogether), reasons(sweater, jeans, worn = often))
        assertEquals(emptyList(), reasons(sweater, jeans, worn = often, timesWorn = mapOf(1L to 50.0, 2L to 50.0)))
        // A little more than chance, but less than the one pattern in it is worth: without the history it scores higher.
        val worn17 = mapOf(1L to 17.0, 2L to 17.0)
        assertEquals(listOf<OutfitReason>(OutfitReason.OftenWornTogether), reasons(sweater, jeans, worn = often, timesWorn = worn17))
        assertEquals(emptyList(), reasons(sweater.copy(isPatternSolid = false), jeans, worn = often, timesWorn = worn17))
    }

    @Test
    fun notWornLatelyCountsFromTheMainPieceWornLast() {
        // Shoes don't count: they go with everything.
        val dates = mapOf(1L to "2026-11-01", 2L to "2026-11-23", 3L to "2026-12-27")
        assertEquals(listOf<OutfitReason>(OutfitReason.NotWornLately(35)), reasons(sweater, jeans, shoes, lastWorn = dates))
        assertEquals(emptyList(), reasons(sweater, jeans, shoes, lastWorn = dates + (2L to "2026-12-20")))
        assertEquals(emptyList(), reasons(sweater, jeans, shoes, lastWorn = dates - 1L))
    }

    @Test
    fun madeForNeedsEveryPieceTagged() {
        val work = EngineOccasion(7, "Work/Business")
        val shirt = item(11, "Top", occasions = longArrayOf(7))
        val trousers = item(12, "Bottom", occasions = longArrayOf(7, 8))
        assertEquals(listOf<OutfitReason>(OutfitReason.MadeFor("Work/Business")), reasons(shirt, trousers, occasion = work))
        assertEquals(emptyList(), reasons(shirt, jeans, occasion = work))
    }

    @Test
    fun twoAtMostAndOneAboutTheWeather() {
        val cold = EngineWeather(-4.0, 3.0, isRaining = false, isWindy = false)
        val dates = mapOf(1L to "2026-10-01", 2L to "2026-10-01")
        val often = mapOf((1L to 2L) to 3, (1L to 3L) to 3, (2L to 3L) to 3, (1L to 4L) to 3, (2L to 4L) to 3, (3L to 4L) to 3)
        assertEquals(
            listOf(OutfitReason.WarmEnough(-4, TemperatureUnit.Celsius), OutfitReason.OftenWornTogether),
            reasons(sweater, jeans, shoes, coat, weather = cold, worn = often, lastWorn = dates),
        )
    }
}
