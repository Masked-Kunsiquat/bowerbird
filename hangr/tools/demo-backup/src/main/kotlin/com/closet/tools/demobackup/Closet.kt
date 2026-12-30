package com.closet.tools.demobackup

import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Random

/**
 * A hand-picked closet of one person: pieces that belong together, and the outfits they wear. Every name is a
 * seeded lookup name (see `DatabaseSeeder`); `ClosetTest` checks that, and that the outfits make sense.
 */
class Closet(val pieces: List<Piece>, val outfits: List<Outfit>, val dirty: Set<String> = emptySet()) {

    data class Piece(
        val key: String,
        /** The dataset row whose photo is used. */
        val photoId: Long,
        val name: String,
        val category: String,
        val subcategory: String,
        val color: String,
        val seasons: Set<String>,
        val occasions: Set<String>,
        val material: String,
        val price: Int,
        val pattern: String,
        val favorite: Boolean,
    )

    /** What a day is about, and the occasion the clothes worn for it are tagged with. */
    enum class Day(val occasions: Set<String>) {
        WORK(setOf("Work/Business")),
        CASUAL(setOf("Casual")),
        DATE(setOf("Date Night")),
        OCCASION(setOf("Formal", "Special Occasion")),
        GYM(setOf("Athletic")),
        HIKE(setOf("Outdoor/Hiking")),
        TRIP(setOf("Vacation")),
        HOME(setOf("Loungewear")),
    }

    data class Outfit(val name: String, val day: Day, val seasons: Set<String>, val pieces: List<String>)

    data class Wear(val date: LocalDate, val outfit: Outfit, val ootd: Boolean)

    /**
     * What was worn over the [days] days up to [today], oldest first: work clothes on weekdays, a beach week in
     * July, dates on some Fridays and Saturdays, always for the season, and never the same outfit twice in five days
     * (on the trip, with its small suitcase, never two days in a row).
     */
    fun wears(today: LocalDate, days: Int, seed: Long): List<Wear> {
        val random = Random(seed)
        val lastWorn = HashMap<String, LocalDate>()
        val wears = ArrayList<Wear>()
        for (back in days - 1 downTo 0) {
            val date = today.minusDays(back.toLong())
            val season = seasonOf(date)
            val main = random.nextInt(100)
            val evening = random.nextInt(100)
            val pick = random.nextInt(1000)
            val eveningPick = random.nextInt(1000)

            fun wear(day: Day, roll: Int, ootd: Boolean) {
                val gap = if (day == Day.TRIP) 2L else 5L
                val options = outfits.filter { o ->
                    o.day == day && season in o.seasons && lastWorn[o.name]?.let { it.plusDays(gap) > date } != true
                }
                if (options.isEmpty()) return
                val outfit = options[roll % options.size]
                lastWorn[outfit.name] = date
                wears += Wear(date, outfit, ootd)
            }

            val weekend = date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY
            val onTrip = date.monthValue == 7 && date.dayOfMonth in 10..16
            when {
                onTrip -> wear(Day.TRIP, pick, ootd = true)

                // Some days are never logged.
                main >= 85 -> Unit

                weekend && main < 3 -> wear(Day.OCCASION, pick, ootd = true)

                weekend && main < 18 -> wear(Day.HIKE, pick, ootd = true)

                weekend && main < 30 -> wear(Day.HOME, pick, ootd = true)

                weekend || main < 10 -> wear(Day.CASUAL, pick, ootd = true)

                else -> wear(Day.WORK, pick, ootd = true)
            }
            val dateNight = date.dayOfWeek == DayOfWeek.FRIDAY || date.dayOfWeek == DayOfWeek.SATURDAY
            when {
                onTrip -> Unit
                dateNight && evening < 40 -> wear(Day.DATE, eveningPick, ootd = false)
                !dateNight && evening < 25 -> wear(Day.GYM, eveningPick, ootd = false)
            }
        }
        return wears
    }

    companion object {
        /** The closets `--closet` knows. */
        val byName: Map<String, Closet> by lazy { mapOf("mens" to MensCloset, "womens" to WomensCloset) }

        fun seasonOf(date: LocalDate): String = when (date.monthValue) {
            in 3..5 -> "Spring"
            in 6..8 -> "Summer"
            in 9..11 -> "Fall"
            else -> "Winter"
        }
    }
}

@Suppress("LongParameterList")
internal fun piece(
    key: String,
    photoId: Long,
    name: String,
    category: String,
    subcategory: String,
    color: String,
    seasons: Set<String>,
    occasions: Set<String>,
    material: String,
    price: Int,
    pattern: String = "Solid",
    favorite: Boolean = false,
) = Closet.Piece(key, photoId, name, category, subcategory, color, seasons, occasions, material, price, pattern, favorite)

internal fun outfit(name: String, day: Closet.Day, seasons: Set<String>, vararg pieces: String) =
    Closet.Outfit(name, day, seasons, pieces.toList())
