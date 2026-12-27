package com.closet.features.recommendations.ai

import co.touchlab.kermit.Logger
import com.closet.core.data.ai.ClothingItemDto
import com.closet.core.data.ai.OutfitAiProvider
import com.closet.core.data.ai.OutfitComboPayload
import com.closet.core.data.model.AiProvider
import com.closet.core.data.repository.AiPreferencesRepository
import com.closet.core.data.repository.ItemAiContextHint
import com.closet.core.data.repository.RecommendationRepository
import com.closet.core.data.util.DataResult
import com.closet.features.recommendations.engine.EngineItem
import com.closet.features.recommendations.engine.OutfitCombo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

private val logger = Logger.withTag("OutfitExplainer")

/**
 * Asks the AI chosen in Settings why each suggested outfit works. It never changes which outfits are shown,
 * or their order.
 */
class OutfitExplainer(
    private val nanoProvider: OnDeviceRecommendationProvider,
    private val openAiProvider: OpenAiProvider,
    private val anthropicProvider: AnthropicProvider,
    private val aiPreferencesRepository: AiPreferencesRepository,
    private val recommendationRepository: RecommendationRepository,
) {
    /** Whether AI is on and the chosen provider is set up. */
    suspend fun isReady(): Boolean = provider() != null

    /** [outfits] with a reason where the AI gave one. Without a usable answer they come back as they are. */
    suspend fun explain(outfits: List<OutfitCombo>): List<OutfitCombo> = try {
        val reasons = provider()?.explainOutfits(payloads(outfits))
            ?.onFailure { logger.w("No reasons for the outfits", it) }
            ?.getOrNull().orEmpty().associate { it.comboId to it.reason }
        outfits.mapIndexed { place, outfit -> outfit.copy(reason = reasons[place]) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.w("No reasons for the outfits", e)
        outfits
    }

    private suspend fun provider(): OutfitAiProvider? {
        val prefs = aiPreferencesRepository
        if (!prefs.getAiEnabled().first()) return null
        return when (prefs.getSelectedProvider().first()) {
            AiProvider.Nano -> nanoProvider.takeIf { prefs.getAiReady().first() }
            AiProvider.OpenAi -> openAiProvider.takeIf { prefs.getOpenAiApiKey().first().isNotBlank() }
            AiProvider.Anthropic -> anthropicProvider.takeIf { prefs.getAnthropicApiKey().first().isNotBlank() }
            // Gemini is for chat only.
            AiProvider.Gemini -> null
        }
    }

    private suspend fun payloads(outfits: List<OutfitCombo>): List<OutfitComboPayload> {
        val ids = outfits.flatMap { outfit -> outfit.items.map { it.id } }.distinct()
        // The kind and material only make for a better sentence.
        val hints = (recommendationRepository.getAiContextHints(ids) as? DataResult.Success)?.data.orEmpty()
        return outfits.mapIndexed { place, outfit ->
            OutfitComboPayload(comboId = place, items = outfit.items.map { it.toDto(hints[it.id]) })
        }
    }
}

private fun EngineItem.toDto(hint: ItemAiContextHint?) = ClothingItemDto(
    id = id,
    name = name,
    clothingType = hint?.subcategoryName,
    material = hint?.primaryMaterial,
    outfitRole = outfitRole,
    layer = warmthLayer,
    colorFamilies = colorFamilies,
    isPatternSolid = isPatternSolid,
)
