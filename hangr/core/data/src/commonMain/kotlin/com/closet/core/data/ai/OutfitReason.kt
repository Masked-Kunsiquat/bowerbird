package com.closet.core.data.ai

import com.closet.core.data.model.TemperatureUnit

/** A true thing that helped hangr choose an outfit (#314). Never praise for colors or style: hangr can't judge that. */
sealed interface OutfitReason {
    /** It reaches the warmth the day's low asks for; [low] is in [unit]. */
    data class WarmEnough(val low: Int, val unit: TemperatureUnit) : OutfitReason

    /** It rains, and a jacket or shoes in it are made for that. */
    data object ForRain : OutfitReason

    /** Every two of its pieces, accessories aside, were often worn on the same day. */
    data object OftenWornTogether : OutfitReason

    /** The top and bottom, or the dress, were last worn [days] days ago or earlier. */
    data class NotWornLately(val days: Int) : OutfitReason

    /** Every piece is tagged for the [occasion] asked for. */
    data class MadeFor(val occasion: String) : OutfitReason
}
