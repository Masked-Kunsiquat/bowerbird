package com.closet.features.recommendations

import com.closet.features.recommendations.engine.OutfitCombo
import com.closet.features.recommendations.model.RelaxationNote
import com.closet.features.recommendations.model.WeatherConditions

/** What the suggestions show: [Asking] → [Loading] → [Results], [NoResults] or [Error], and "Change" goes back to [Asking]. */
sealed interface RecommendationUiState {

    /** The page that asks for the occasion and the weather; what is filled in is [RecommendationViewModel.form]. */
    data object Asking : RecommendationUiState

    /** Outfits are being put together, or the page to ask is waiting for the temperature unit. */
    data object Loading : RecommendationUiState

    /**
     * @property combos Up to 3 outfits, best first.
     * @property occasionId The occasion asked for, or null for any.
     * @property weather The weather asked for, or null to ignore it.
     * @property notes One line per requirement the engine relaxed for this run, in priority
     *   order (shown above the outfits); empty when nothing was relaxed.
     * @property includeWash Whether pieces in the wash were allowed; "Show others" keeps it.
     */
    data class Results(
        val combos: List<OutfitCombo>,
        val occasionId: Long?,
        val weather: WeatherConditions?,
        val notes: List<RelaxationNote> = emptyList(),
        val includeWash: Boolean = false,
    ) : RecommendationUiState

    /** No outfit could be put together, for example because the closet is too small. Not an error. */
    data object NoResults : RecommendationUiState

    /** Something went wrong; [message] is the technical reason, if there is one. */
    data class Error(val message: String?) : RecommendationUiState
}
