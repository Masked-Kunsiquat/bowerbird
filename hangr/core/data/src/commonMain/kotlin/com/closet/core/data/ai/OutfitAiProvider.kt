package com.closet.core.data.ai

/**
 * An AI that says why an outfit works. hangr's own engine always chooses the outfits: asked to choose from
 * its ranked list, Gemini Nano took whatever came first, also with the list in reverse (#303).
 *
 * Implementations: `NanoProvider` (on the phone, `platform/gms`), `OpenAiProvider` (any OpenAI-compatible
 * endpoint) and `AnthropicProvider`.
 */
interface OutfitAiProvider {
    /**
     * One sentence for each of [outfits] on why its pieces go together; an outfit the AI said nothing usable
     * about is missing. [Result.failure] on any error: the outfits are then shown without a reason.
     */
    suspend fun explainOutfits(outfits: List<OutfitComboPayload>): Result<List<OutfitReason>>
}
