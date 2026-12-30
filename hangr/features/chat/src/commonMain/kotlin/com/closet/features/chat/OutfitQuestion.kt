package com.closet.features.chat

import com.closet.core.data.ai.OutfitRequest
import com.closet.core.data.ai.SaidWeather
import com.closet.core.data.model.TemperatureUnit
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.plus

/**
 * Reads "what should I wear to a job interview tomorrow?" into an [OutfitRequest]. English only.
 *
 * It takes away every word it knows: how an outfit is asked for, the occasion, the day, the weather and
 * filler. If anything is left ("never", "with my black jeans", "to a quinceanera"), or two occasions are
 * named, the question asks for more than hangr's suggestions can promise, and it stays the assistant's.
 */
internal object OutfitQuestion {

    private const val PICK = "show|give|pick|choose|find|suggest|recommend|make|create|build|get|put together"

    private val ASKS = Regex(
        """\boutfit\b|\b(?:what|which)(?: outfit)? (?:should|can|could|shall|would|do) i (?:wear|put on)\b|\bwhat to wear\b|""" +
            """\b(?:$PICK)(?: me| us)?(?: out)? something\b|\bsomething to wear\b""",
    )

    /** "Show me my outfit for today" is about one that exists. "For my interview" is fine. */
    private val AN_EXISTING_OUTFIT = Regex("""\bmy (?:\w+ )?outfit""")

    private val OCCASIONS = listOf(
        "Work/Business" to "job interviews?|interviews?|(?:business )?meetings?|work|office|business|presentation|conference",
        "Date Night" to "(?:first |second )?date(?: night)?",
        "Special Occasion" to "weddings?|(?:birthday |christmas |engagement |cocktail )?party|gala|graduation|baptism",
        "Formal" to "formal|black[- ]tie|funeral|opera",
        "Athletic" to "gym|workout|working out|work out|training|exercis(?:e|ing)|yoga|running|jogging|run",
        "Outdoor/Hiking" to "hike|hiking|camping",
        "Vacation" to "beach(?: (?:trip|day|vacation))?|vacation|holiday|trip|travel(?:l?ing)?|sightseeing",
        "Loungewear" to "lounging|staying (?:home|in)|stay(?:ing)? at home|at home|around the house",
        "Casual" to "casual|errands|brunch",
    ).map { (name, words) -> name to Regex("""\b(?:$words)\b""") }

    private val WEEKDAY = Regex("""\b(?:on |this )?(monday|tuesday|wednesday|thursday|friday|saturday|sunday)\b""")
    private val WEEKEND = Regex("""\b(?:this |the )?weekend\b""")
    private val TOMORROW = Regex("""\btomorrow\b""")
    private val TODAY = Regex("""\b(?:today|tonight|right now|now)\b""")

    private val DEGREES = Regex("""(?<![\w.])(-?\d{1,3}) ?(?:°|degrees?|deg)(?: ?(celsius|centigrade|c|fahrenheit|f)\b)?""")
    private val SNOW = Regex("""\b(?:snow(?:s|y|ing)?|freezing|frost)\b""")
    private val COLD = Regex("""\b(?:cold|chilly|winter)\b""")
    private val WARM = Regex("""\b(?:warm|sunny)\b""")
    private val HOT = Regex("""\b(?:hot|summer|heat)\b""")
    private val RAIN = Regex("""\b(?:rain(?:s|y|ing)?|wet|drizzl(?:e|ing)|storm(?:y)?)\b""")
    private val WIND = Regex("""\bwindy?\b""")

    private val FOR_MY = Regex("""\b(?:for|to|on|at) my\b""")
    private val FILLER = Regex(
        """\b(?:$PICK|a|an|the|me|us|i'm|i|am|it's|it|is|if|when|for|to|at|on|in|of|and|or|please|pls|plz|good|nice|great|some|any|something|""" +
            """weather|day|morning|afternoon|evening|night|this|there|be|will|going|go|out|outside|hey|hi|hello|hangr|just|so|ok|okay|""" +
            """help|should|shall|do|can|could|would|you|like|what's|what|which|wear|put on|outfit|ideas?|need|want|have|really|kind|sort|maybe)\b""",
    )
    private val SPACES = Regex("""\s+""")

    /** Null when [message] asks for anything else. [unit] is what "40 degrees" means without a C or F. */
    fun read(message: String, today: LocalDate, unit: TemperatureUnit): OutfitRequest? {
        val lower = message.lowercase().replace('’', '\'').replace(SPACES, " ").trim()
        if (!ASKS.containsMatchIn(lower) || AN_EXISTING_OUTFIT.containsMatchIn(lower)) return null

        val rest = Rest(lower)
        val temperatures = temperatures(rest, unit)
        val rain = rest.take(RAIN) != null
        val wind = rest.take(WIND) != null
        val days = days(rest, today)
        val occasions = OCCASIONS.filter { (_, words) -> rest.take(words) != null }.map { it.first }
        rest.take(FOR_MY)
        rest.take(FILLER)
        // "Hot or cold", "today and tomorrow" and "a work party" are two questions in one.
        if (rest.hasWords() || temperatures.size > 1 || days.size > 1 || occasions.size > 1) return null

        val range = temperatures.firstOrNull()
        return OutfitRequest(
            date = days.firstOrNull() ?: today,
            occasion = occasions.firstOrNull(),
            said = if (range == null && !rain && !wind) null else SaidWeather(range?.start, range?.endInclusive, rain, wind),
        )
    }

    /** The day's low and high in Celsius for each way a temperature is named; the words get rough ones. */
    private fun temperatures(rest: Rest, unit: TemperatureUnit): List<ClosedFloatingPointRange<Double>> {
        val degrees = rest.take(DEGREES)?.let { found ->
            val said = found.groupValues[1].toDouble()
            val scale = found.groupValues[2]
            val saidIn = if (scale.isEmpty()) {
                unit
            } else if (scale.startsWith("f")) {
                TemperatureUnit.Fahrenheit
            } else {
                TemperatureUnit.Celsius
            }
            saidIn.toCelsius(said)
        }
        val snow = rest.take(SNOW) != null
        val cold = rest.take(COLD) != null
        return listOfNotNull(
            degrees?.let { it..it },
            (-4.0..1.0).takeIf { snow },
            (1.0..7.0).takeIf { cold && !snow },
            (16.0..23.0).takeIf { rest.take(WARM) != null },
            (22.0..31.0).takeIf { rest.take(HOT) != null },
        )
    }

    /** The days named. A weekday is the next one, today included. */
    private fun days(rest: Rest, today: LocalDate): List<LocalDate> = listOfNotNull(
        rest.take(TOMORROW)?.let { today.plus(1, DateTimeUnit.DAY) },
        rest.take(WEEKDAY)?.let { found -> today.next(DayOfWeek.entries.first { it.name.lowercase() == found.groupValues[1] }) },
        rest.take(WEEKEND)?.let { if (today.dayOfWeek == DayOfWeek.SUNDAY) today else today.next(DayOfWeek.SATURDAY) },
        rest.take(TODAY)?.let { today },
    ).distinct()

    private fun LocalDate.next(day: DayOfWeek): LocalDate =
        plus((day.isoDayNumber - dayOfWeek.isoDayNumber + 7) % 7, DateTimeUnit.DAY)

    /** The part of a question not understood yet. */
    private class Rest(private var text: String) {
        /** Takes out [words] when they are said once or in the same way again; the match, or null. */
        fun take(words: Regex): MatchResult? {
            val first = words.find(text) ?: return null
            // A second weekday or temperature stays in, so the question isn't answered for the first one only.
            text = words.replace(text) { if (it.groupValues.drop(1) == first.groupValues.drop(1)) " " else it.value }
            return first
        }

        fun hasWords(): Boolean = text.any { it.isLetterOrDigit() }
    }
}
