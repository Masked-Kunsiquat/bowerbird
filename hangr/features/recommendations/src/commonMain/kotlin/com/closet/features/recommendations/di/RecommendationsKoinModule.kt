package com.closet.features.recommendations.di

import com.closet.features.recommendations.RecommendationViewModel
import com.closet.features.recommendations.engine.OutfitRecommendationEngine
import com.closet.core.data.ai.OutfitSuggester
import com.closet.features.recommendations.EngineOutfitSuggester
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Koin module for the recommendations feature. */
val recommendationsModule = module {
    singleOf(::OutfitRecommendationEngine)
    single<OutfitSuggester> {
        EngineOutfitSuggester(
            recommendationRepository = get(),
            engine = get(),
            weatherRepository = get(),
            lookupRepository = get(),
            weatherPreferences = get(),
        )
    }
    viewModel {
        RecommendationViewModel(
            recommendationRepository = get(),
            engine = get(),
            weatherRepository = get(),
            weatherPrefsRepo = get(),
            outfitRepository = get(),
            suggestionWearer = get(),
            lookupRepository = get(),
            imagePathResolver = get(),
            aiPrefsRepo = get(),
            clock = get(),
        )
    }
}
