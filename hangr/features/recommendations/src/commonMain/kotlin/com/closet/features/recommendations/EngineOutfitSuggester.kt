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
import com.closet.core.data.util.DataResult
import com.closet.features.recommendations.engine.OutfitRecommendationEngine
import com.closet.features.recommendations.engine.Requirement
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
        val input = pipeline.engineInput(run) ?: return SuggestedOutfit(emptyList(), weather)
        val result = withContext(computationDispatcher) { pipeline.recommend(input, run) }
        // A relaxed requirement is one the whole page can't meet; one of its outfits still may.
        // Each is checked with the kept ones, because a kept coat raises what counts as too warm.
        val plan = planDay(input)
        val kept = plan.active - result.relaxed
        val (outfit, misses) = result.combos
            .map { combo -> combo to result.relaxed.sorted().filterNot { engine.meetsAll(combo.items, plan, kept + it) } }
            .minByOrNull { (_, misses) -> misses.size }
            ?: return SuggestedOutfit(emptyList(), weather)
        // A guessed temperature is no reason.
        val reasons = outfitReasons(outfit.items, input, engine, weatherPreferences.getTemperatureUnit().first())
            .filterNot { it is OutfitReason.WarmEnough && weather?.guessed == true }
        return SuggestedOutfit(outfit.items.map { it.id }, weather, misses.map { it.miss() }, reasons)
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
        const val GUESSED_LOW_C = 10.0
        const val GUESSED_HIGH_C = 16.0
    }
}
