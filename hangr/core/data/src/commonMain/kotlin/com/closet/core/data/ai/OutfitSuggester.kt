package com.closet.core.data.ai

import kotlinx.datetime.LocalDate

/** An outfit someone asks for in words. [occasion] is a seeded occasion name; null for any day. [pieces]: the outfit has one of these. */
data class OutfitRequest(
    val date: LocalDate,
    val occasion: String? = null,
    val said: SaidWeather? = null,
    val pieces: Set<Long> = emptySet(),
)

/** The weather a question names itself. What it leaves out (null, false) comes from the forecast. */
data class SaidWeather(
    val lowC: Double? = null,
    val highC: Double? = null,
    val isRaining: Boolean = false,
    val isWindy: Boolean = false,
)

/** What a suggested outfit doesn't live up to, because nothing clean does. */
enum class OutfitMiss { OCCASION, SHOES, WARMTH, COAT, RAIN, TOO_WARM }

/** The weather an outfit was chosen for. [guessed]: rain or wind was asked for, but there was no forecast for the temperatures. */
data class OutfitWeather(
    val lowC: Double,
    val highC: Double,
    val isRaining: Boolean = false,
    val isWindy: Boolean = false,
    val guessed: Boolean = false,
)

/** [itemIds] is empty when the clean clothes don't make an outfit. [weather] is null when there was none to go by. */
data class SuggestedOutfit(
    val itemIds: List<Long>,
    val weather: OutfitWeather? = null,
    val misses: List<OutfitMiss> = emptyList(),
    val reasons: List<OutfitReason> = emptyList(),
)

/**
 * hangr's own outfit suggestions for one question, without any AI. Implemented by the recommendations
 * feature; the chat asks through this, so neither feature depends on the other.
 */
fun interface OutfitSuggester {
    /** Throws when the wardrobe can't be read. */
    suspend fun suggest(request: OutfitRequest): SuggestedOutfit
}
