package com.closet.features.recommendations

import com.closet.core.data.ai.OutfitMiss
import com.closet.core.data.ai.OutfitReason
import com.closet.core.data.ai.OutfitRequest
import com.closet.core.data.ai.OutfitSuggester
import com.closet.core.data.ai.OutfitWeather
import com.closet.core.data.ai.SuggestedOutfit
import com.closet.core.data.repository.LookupRepository
import com.closet.core.data.repository.RecommendationRepository
import com.closet.core.data.repository.WeatherPreferencesRepository
import com.closet.core.data.repository.WeatherRepository
import com.closet.features.recommendations.engine.EngineInput
import com.closet.features.recommendations.engine.EngineItem
import com.closet.features.recommendations.engine.OutfitRecommendationEngine
import com.closet.features.recommendations.engine.Requirement
import com.closet.features.recommendations.engine.Slots
import com.closet.features.recommendations.engine.learning.TasteWeights
import com.closet.features.recommendations.engine.planDay
import com.closet.features.recommendations.model.WeatherConditions
import com.closet.features.recommendations.model.outfitReasons
import com.closet.features.recommendations.model.toConditions
import kotlin.random.Random
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import shared.base.result.DataResult

/**
 * One outfit for a day from the page the suggestions screen shows first: the best of those that
 * miss the fewest of the day's requirements. Clean clothes only, and the same pick for the same question all day.
 */
class EngineOutfitSuggester(
    recommendationRepository: RecommendationRepository,
    private val engine: OutfitRecommendationEngine,
    private val weatherRepository: WeatherRepository,
    private val lookupRepository: LookupRepository,
    private val weatherPreferences: WeatherPreferencesRepository,
    private val computationDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : OutfitSuggester {

    // Learned taste is paused (see RecommendationViewModel), so the default weights are the screen's too.
    private val pipeline = RecommendationPipeline(recommendationRepository, engine, computationDispatcher) { TasteWeights.DEFAULT }

    override suspend fun suggest(request: OutfitRequest): SuggestedOutfit {
        val weather = weather(request)
        val run = PipelineRequest(
            today = request.date,
            occasionId = request.occasion?.let { name -> lookupRepository.getOccasions().first().first { it.name == name }.id },
            weather = weather?.let { WeatherConditions(it.lowC, it.highC, it.isRaining, it.isWindy) },
            topN = OutfitRecommendationEngine.TOP_N,
            jitter = Random(request.date.toEpochDays()),
            shownPage = true,
        )
        val all = pipeline.engineInput(run) ?: return SuggestedOutfit(emptyList(), weather)
        val found = withContext(computationDispatcher) {
            if (request.pieces.isEmpty()) best(all, run) else around(request.pieces, all, run)
        } ?: return SuggestedOutfit(emptyList(), weather)
        // A guessed temperature is no reason.
        val reasons = outfitReasons(found.items, all, engine, weatherPreferences.getTemperatureUnit().first())
            .filterNot { it is OutfitReason.WarmEnough && weather?.guessed == true }
        return SuggestedOutfit(found.items.map { it.id }, weather, found.misses.map { it.miss() }, reasons)
    }

    private class Found(val items: List<EngineItem>, val misses: List<Requirement>)

    /** The outfit of the page that misses the least; only those with one of [having], when given. */
    private fun best(input: EngineInput, run: PipelineRequest, having: Set<Long>? = null): Found? {
        val result = pipeline.recommend(input, run)
        // A relaxed requirement is one the whole page can't meet; one of its outfits still may.
        // Each is checked with the kept ones, because a kept coat raises what counts as too warm.
        val plan = planDay(input)
        val kept = plan.active - result.relaxed
        return result.combos
            .filter { combo -> having == null || combo.items.any { it.id in having } }
            .map { combo -> Found(combo.items, result.relaxed.sorted().filterNot { engine.meetsAll(combo.items, plan, kept + it) }) }
            .minByOrNull { it.misses.size }
    }

    /**
     * An outfit with one of [pieces]. The engine chooses from a closet where nothing else can take their
     * place; a piece it can do without (shoes, a coat, a bag) and left out is added to the outfit it chose.
     */
    private fun around(pieces: Set<Long>, all: EngineInput, run: PipelineRequest): Found? {
        // Words can name two kinds ("denim jacket" may be a top too): go by the kind most of them are.
        val named = all.candidates.filter { it.id in pieces && it.isClean }.groupBy { it.outfitRole }.values.maxByOrNull { it.size } ?: return null
        val ids = named.map { it.id }.toSet()
        val role = named.first().outfitRole

        fun closet(underIt: Boolean) = all.copy(
            candidates = all.candidates.filter {
                when {
                    it.outfitRole == role -> it.id in ids || (underIt && !Slots.isMidLayer(it))

                    role == "Top" || role == "Bottom" -> it.outfitRole != "OnePiece"

                    role == "OnePiece" -> it.outfitRole != "Top" && it.outfitRole != "Bottom"

                    // A tie needs a shirt under it.
                    named.all(Slots::needsShirt) -> it.outfitRole != "OnePiece" && (it.outfitRole != "Top" || Slots.isShirt(it))

                    else -> true
                }
            },
        )
        if (named.all(Slots::isMidLayer)) best(closet(underIt = true), run, having = ids)?.let { return it }
        val input = closet(underIt = false)
        best(input, run, having = ids)?.let { return it }

        val without = best(input, run) ?: return null
        val items = without.items.take(MAX_PIECES - 1) + named.maxBy { engine.itemScore(it, all) }
        val plan = planDay(input)
        val met = plan.active.filter { engine.meetsAll(items, plan, setOf(it)) }.toSet()
        return Found(items, (plan.active - met).sorted())
    }

    /** What was said, over the day's forecast. Said temperatures replace the forecast as a whole: they mean another day or place. */
    private suspend fun weather(request: OutfitRequest): OutfitWeather? {
        val said = request.said
        val saidLow = said?.lowC
        if (saidLow != null) return OutfitWeather(saidLow, said.highC ?: saidLow, said.isRaining, said.isWindy)
        val forecast = (weatherRepository.getForecast() as? DataResult.Success)?.data?.firstOrNull { it.date == request.date }
        if (forecast == null) {
            // Without a temperature the engine can't mind the rain, so take a cool day.
            return said?.let { OutfitWeather(GUESSED_LOW_C, GUESSED_HIGH_C, it.isRaining, it.isWindy, guessed = true) }
        }
        val day = forecast.toConditions()
        return OutfitWeather(
            lowC = forecast.tempLow,
            highC = forecast.tempHigh,
            isRaining = said?.isRaining == true || day.isRaining,
            isWindy = said?.isWindy == true || day.isWindy,
        )
    }

    private fun Requirement.miss() = when (this) {
        Requirement.OCCASION -> OutfitMiss.OCCASION
        Requirement.FOOTWEAR -> OutfitMiss.SHOES
        Requirement.WARMTH -> OutfitMiss.WARMTH
        Requirement.COAT -> OutfitMiss.COAT
        Requirement.RAIN -> OutfitMiss.RAIN
        Requirement.NOT_TOO_WARM -> OutfitMiss.TOO_WARM
    }

    private companion object {
        /** As many as the engine puts in an outfit, and the chat shows. */
        const val MAX_PIECES = 7
        const val GUESSED_LOW_C = 10.0
        const val GUESSED_HIGH_C = 16.0
    }
}
