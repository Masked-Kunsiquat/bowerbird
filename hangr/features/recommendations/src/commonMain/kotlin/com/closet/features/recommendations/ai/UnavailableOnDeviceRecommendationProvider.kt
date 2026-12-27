package com.closet.features.recommendations.ai

import shared.nano.NanoInitResult
import shared.nano.NanoInitializer
import com.closet.core.data.ai.OutfitAiProvider
import com.closet.core.data.ai.OutfitComboPayload
import com.closet.core.data.ai.OutfitReason
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * No-op [OnDeviceRecommendationProvider] for builds without Play Services.
 *
 * Google Play Services and the MLKit GenAI Prompt API are not included in the
 * FOSS build. This stub satisfies the [OutfitAiProvider] and [NanoInitializer]
 * bindings so the rest of the codebase compiles unchanged.
 *
 * - [initNanoFlow] immediately emits [NanoInitResult.NotSupported], which causes
 *   [com.closet.features.settings.SettingsViewModel] to disable the AI toggle
 *   and show "Not supported on this device" — the same path a real unsupported
 *   device takes.
 * - [explainOutfits] returns failure, so outfits are shown without a reason.
 */
class UnavailableOnDeviceRecommendationProvider : OnDeviceRecommendationProvider {

    override fun initNanoFlow(): Flow<NanoInitResult> =
        flowOf(NanoInitResult.NotSupported)

    override suspend fun explainOutfits(outfits: List<OutfitComboPayload>): Result<List<OutfitReason>> = Result.failure(
        UnsupportedOperationException("On-device AI is not available in the FOSS build")
    )
}
