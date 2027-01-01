package com.closet.features.recommendations

import com.closet.core.data.model.TemperatureUnit
import com.closet.features.recommendations.model.WeatherConditions
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * The page that asks, as it is filled in. Temperatures are text in [unit]. [forecast] is what filled
 * the weather in, so that a temperature left as it was shown keeps its exact value.
 */
data class SuggestionForm(
    val occasionId: Long? = null,
    val low: String = "",
    val high: String = "",
    val isRaining: Boolean = false,
    val isWindy: Boolean = false,
    val includeWash: Boolean = false,
    val unit: TemperatureUnit = TemperatureUnit.Celsius,
    val forecast: WeatherConditions? = null,
) {
    /** The weather to dress for, or null without a temperature: rain and wind only count together with one. */
    fun weather(): WeatherConditions? = WeatherConditions(
        tempLowC = enteredTemp(low, unit, forecast?.tempLowC),
        tempHighC = enteredTemp(high, unit, forecast?.tempHighC),
        isRaining = isRaining,
        isWindy = isWindy,
    ).takeIf { it.tempLowC != null || it.tempHighC != null }

    fun filledIn(forecast: WeatherConditions) = copy(
        low = forecast.tempLowC?.let { shownTemp(it, unit) }.orEmpty(),
        high = forecast.tempHighC?.let { shownTemp(it, unit) }.orEmpty(),
        isRaining = forecast.isRaining,
        isWindy = forecast.isWindy,
        forecast = forecast,
    )

    val hasWeather: Boolean get() = low.isNotEmpty() || high.isNotEmpty() || isRaining || isWindy

    /** Whether the weather is still the forecast's, and not changed by hand. */
    val isForecast: Boolean get() = forecast != null && sameWeather(filledIn(forecast))

    fun withoutWeather() = copy(low = "", high = "", isRaining = false, isWindy = false)

    fun sameWeather(other: SuggestionForm) =
        low == other.low && high == other.high && isRaining == other.isRaining && isWindy == other.isWindy
}

/** A temperature as the field shows it: whole degrees in °F, no trailing ".0" in °C. */
internal fun shownTemp(celsius: Double, unit: TemperatureUnit): String = when {
    unit == TemperatureUnit.Fahrenheit -> unit.fromCelsius(celsius).roundToInt().toString()
    celsius == floor(celsius) -> celsius.toInt().toString()
    else -> celsius.toString()
}

/** Whether [text] is a temperature, or the start of one, with a point or a comma. */
internal fun isTempSoFar(text: String): Boolean = TEMP_SO_FAR.matches(text)

private val TEMP_SO_FAR = Regex("""-?\d*([.,]\d*)?""")

/** What the field holds, in °C; null when it is no number. A [forecast] left as it was shown keeps its exact value. */
internal fun enteredTemp(text: String, unit: TemperatureUnit, forecast: Double? = null): Double? =
    if (forecast != null && text == shownTemp(forecast, unit)) forecast else text.replace(',', '.').toDoubleOrNull()?.let(unit::toCelsius)
