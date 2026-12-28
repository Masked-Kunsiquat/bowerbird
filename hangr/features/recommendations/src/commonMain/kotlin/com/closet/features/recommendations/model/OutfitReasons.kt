package com.closet.features.recommendations.model

import com.closet.core.data.ai.OutfitReason
import com.closet.core.data.model.TemperatureUnit
import com.closet.features.recommendations.engine.EngineInput
import com.closet.features.recommendations.engine.EngineItem
import com.closet.features.recommendations.engine.OutfitRecommendationEngine
import com.closet.features.recommendations.engine.PairScorer
import com.closet.features.recommendations.engine.Requirement
import com.closet.features.recommendations.engine.planDay
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

/**
 * Up to two true reasons why the engine chose [items] (#314): one about the weather, since a page's outfits share
 * that, then what is about this outfit. Empty when there is nothing to say.
 */
internal fun outfitReasons(
    items: List<EngineItem>,
    input: EngineInput,
    engine: OutfitRecommendationEngine,
    unit: TemperatureUnit,
): List<OutfitReason> {
    val plan = planDay(input)
    fun keeps(vararg requirements: Requirement) = requirements.first() in plan.active &&
        engine.meetsAll(items, plan, plan.active intersect requirements.toSet())

    val low = plan.lowC
    val weather = when {
        keeps(Requirement.RAIN) -> OutfitReason.ForRain
        low != null && keeps(Requirement.WARMTH, Requirement.COAT, Requirement.NOT_TOO_WARM) -> OutfitReason.WarmEnough(unit.fromCelsius(low).roundToInt(), unit)
        else -> null
    }
    return listOfNotNull(
        weather,
        OutfitReason.OftenWornTogether.takeIf { oftenWornTogether(items, input) && historyHelped(items, input) },
        notWornLately(items, input),
        input.occasion?.takeIf { occasion -> items.all { occasion.id in it.occasionIds } }?.let { OutfitReason.MadeFor(it.name) },
    ).take(MAX_REASONS)
}

private fun oftenWornTogether(items: List<EngineItem>, input: EngineInput): Boolean {
    val ids = items.filter { it.outfitRole != "Accessory" }.map { it.id }.sorted()
    return ids.size > 1 && ids.indices.all { i ->
        (i + 1 until ids.size).all { j -> (input.wornPairs[ids[i] to ids[j]] ?: 0) >= OFTEN }
    }
}

/** Whether the engine's habit term raised this outfit's score: pieces worn all the time meet three times without going together. */
private fun historyHelped(items: List<EngineItem>, input: EngineInput): Boolean = items.indices.sumOf { i ->
    (i + 1 until items.size).sumOf { j ->
        ln(PairScorer.history(items[i], items[j], input.coWear, input.itemNeighbors, input.subcategoryCoWear).lift)
    }
} > 0.0

/** From the same day on as the engine's own bonus for it. A piece that was never worn has no date to count from. */
private fun notWornLately(items: List<EngineItem>, input: EngineInput): OutfitReason? {
    val today = input.today ?: return null
    val days = items.filter { it.outfitRole in OutfitRecommendationEngine.CORE_ROLES }.map { item ->
        val worn = input.lastWornDates[item.id]?.lastWornDate ?: return null
        runCatching { LocalDate.parse(worn.take(10)) }.getOrNull()?.daysUntil(today) ?: return null
    }
    return days.minOrNull()?.takeIf { it >= OutfitRecommendationEngine.STALE_WEAR_DAYS }?.let { OutfitReason.NotWornLately(it) }
}

private const val MAX_REASONS = 2
private const val OFTEN = 3
