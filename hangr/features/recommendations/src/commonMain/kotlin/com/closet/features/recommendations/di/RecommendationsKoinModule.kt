package com.closet.features.recommendations.di

import com.closet.features.recommendations.RecommendationViewModel
import com.closet.features.recommendations.engine.OutfitRecommendationEngine
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Koin module for the recommendations feature. */
val recommendationsModule = module {
    singleOf(::OutfitRecommendationEngine)
    viewModel {
        RecommendationViewModel(
            recommendationRepository = get(),
            engine = get(),
            weatherRepository = get(),
            outfitRepository = get(),
            lookupRepository = get(),
            imagePathResolver = get(),
            aiPrefsRepo = get(),
            clock = get(),
        )
    }
}
