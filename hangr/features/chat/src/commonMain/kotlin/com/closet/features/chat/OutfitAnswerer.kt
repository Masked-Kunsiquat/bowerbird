package com.closet.features.chat

import com.closet.core.data.ai.ChatResponse
import com.closet.core.data.ai.OutfitMiss
import com.closet.core.data.ai.OutfitRequest
import com.closet.core.data.ai.OutfitSuggester
import com.closet.core.data.ai.OutfitWeather
import com.closet.core.data.ai.tools.PieceFinder
import com.closet.core.data.model.TemperatureUnit
import com.closet.core.data.model.WashStatus
import com.closet.core.data.repository.WeatherPreferencesRepository
import com.closet.core.data.time.AppClock
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.format.DayOfWeekNames
import kotlinx.datetime.format.MonthNames
import kotlinx.datetime.format.Padding
import kotlinx.datetime.format.char
import kotlinx.datetime.plus

/**
 * Answers a plain question for an outfit ([OutfitQuestion]) with hangr's own suggestion, and says which
 * weather it went by and what the outfit lacks. Needs no AI, so it works on every phone and flavor.
 */
class OutfitAnswerer(
    private val suggester: OutfitSuggester,
    private val weatherPreferences: WeatherPreferencesRepository,
    private val clock: AppClock,
    private val finder: PieceFinder,
) {
    /** Null when [message] asks for something else, or for more than the suggestions can answer. */
    suspend fun answer(message: String): ChatResponse? {
        val today = clock.today()
        val unit = weatherPreferences.getTemperatureUnit().first()
        val around = PiecesQuestion.around(message)
        val plain = OutfitQuestion.read(around?.outfit ?: message, today, unit) ?: return null
        val named = around?.let { finder.find(it.pieces, onePiece = true) ?: return null }.orEmpty()
        if (around != null) {
            if (named.isEmpty()) return ChatResponse.Text("I can't find “${around.pieces}” in your closet.")
            if (named.none { it.item.washStatus == WashStatus.Clean }) {
                return ChatResponse.Text("I'd build an outfit around your ${around.pieces}, but nothing like that is clean right now.")
            }
        }
        val request = plain.copy(pieces = named.map { it.item.id }.toSet())
        val outfit = suggester.suggest(request)
        val asked = listOfNotNull(around?.let { "with your ${it.pieces}" }, asked(request, today)).joinToString(" ")
        if (outfit.itemIds.isEmpty()) {
            return ChatResponse.Text("I can't put together an outfit $asked from your clean clothes. It takes a top and a bottom, or a dress.")
        }
        val sentences = listOf(introduction(asked, outfit.weather, unit)) + outfit.misses.map { it.inWords(request) }
        return ChatResponse.WithOutfit(sentences.joinToString(" "), outfit.itemIds, reason = "", date = request.date, reasons = outfit.reasons)
    }

    /** "for work tomorrow", "for Friday, January 1". */
    private fun asked(request: OutfitRequest, today: LocalDate): String {
        val occasion = request.occasion?.let { FOR.getValue(it) }
        val day = when (request.date) {
            today -> "today"
            today.plus(1, DateTimeUnit.DAY) -> "tomorrow"
            else -> if (occasion == null) DAY.format(request.date) else "on ${DAY.format(request.date)}"
        }
        return "${occasion ?: "for"} $day"
    }

    private fun introduction(asked: String, weather: OutfitWeather?, unit: TemperatureUnit): String {
        if (weather == null) return "Here's an outfit $asked. I have no forecast, so it doesn't take the weather into account."
        val (from, to) = listOf(weather.lowC, weather.highC)
            .map { unit.fromCelsius(it).roundToInt() }
        val degrees = if (from == to) "$from ${unit.label}" else "$from to $to ${unit.label}"
        val sky = listOfNotNull("rain".takeIf { weather.isRaining }, "wind".takeIf { weather.isWindy }).joinToString(" and ")
        val guess = if (weather.guessed) " I have no forecast, so the temperatures are a guess." else ""
        return "Here's an outfit $asked, going by $degrees${if (sky.isEmpty()) "" else " with $sky"}.$guess"
    }

    private fun OutfitMiss.inWords(request: OutfitRequest) = when (this) {
        OutfitMiss.OCCASION -> "Not everything in it is meant ${FOR[request.occasion] ?: "for this"}."
        OutfitMiss.SHOES -> "It has no shoes."
        OutfitMiss.WARMTH -> "It may not be warm enough."
        OutfitMiss.COAT -> "It has no coat, and it's cold out."
        OutfitMiss.RAIN -> "It isn't made for rain."
        OutfitMiss.TOO_WARM -> "It may be too warm."
    }

    private companion object {
        /** Without the year: a forecast never reaches further than a week. */
        val DAY = LocalDate.Format {
            dayOfWeek(DayOfWeekNames.ENGLISH_FULL)
            chars(", ")
            monthName(MonthNames.ENGLISH_FULL)
            char(' ')
            day(padding = Padding.NONE)
        }

        val FOR = mapOf(
            "Casual" to "for a casual day",
            "Work/Business" to "for work",
            "Formal" to "for something formal",
            "Athletic" to "for a workout",
            "Loungewear" to "for relaxing at home",
            "Date Night" to "for a date",
            "Vacation" to "for a trip",
            "Outdoor/Hiking" to "for a hike",
            "Special Occasion" to "for a special occasion",
        )
    }
}
