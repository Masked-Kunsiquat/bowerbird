package com.closet.features.recommendations.ai

import com.closet.core.data.ai.OutfitAiProvider
import shared.nano.NanoInitializer

/**
 * On-device (Gemini Nano) reasons for outfits. The full flavor backs it with ML Kit GenAI;
 * builds without Play Services bind [UnavailableOnDeviceRecommendationProvider].
 */
interface OnDeviceRecommendationProvider : OutfitAiProvider, NanoInitializer
