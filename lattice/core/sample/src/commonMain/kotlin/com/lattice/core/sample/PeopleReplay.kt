package com.lattice.core.sample

import com.lattice.core.data.db.LatticeDatabase
import kotlin.math.pow
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate

/** An entry as the replay sees it: when, and who by number. No text and no names. */
internal data class ReplayEntry(val at: Long, val date: LocalDate, val with: Set<Long>, val mentioned: Set<Long>)

/** How one way of ordering the people did. [better] and [worse] count against today's order, person by person. */
data class RuleResult(val rule: String, val found: Int, val better: Int, val worse: Int)

/**
 * What the replay counted (#64). [asked]: how often someone who had been there before was marked again without being
 * linked in the text. [firstTimes]: marked for the first time, which no order can foresee. [linked]: in the text, so
 * they have a row of their own (#421).
 */
data class ReplayResult(val asked: Int, val firstTimes: Int, val linked: Int, val rules: List<RuleResult>)

private const val DAY = 86_400_000.0
private const val SHOWN = 3

/** A past time with someone. */
private class Past(val at: Long, val day: DayOfWeek)

private class Now(val at: Long, val day: DayOfWeek, val mentionedToday: Set<Long>)

private class Rule(val name: String, val score: (person: Long, past: List<Past>, now: Now) -> Double)

private fun faded(past: List<Past>, now: Now, halfLifeDays: Int) = past.sumOf { 0.5.pow((now.at - it.at) / DAY / halfLifeDays) }

private val RULES = listOf(
    // Today's order decides every tie, so a rule that says nothing is today's order.
    Rule("last seen (today)") { _, _, _ -> 0.0 },
    Rule("most often") { _, past, _ -> past.size.toDouble() },
    Rule("fade 7 days") { _, past, now -> faded(past, now, 7) },
    Rule("fade 14 days") { _, past, now -> faded(past, now, 14) },
    Rule("fade 30 days") { _, past, now -> faded(past, now, 30) },
    Rule("fade 60 days") { _, past, now -> faded(past, now, 60) },
    Rule("fade 14 + weekday") { _, past, now -> faded(past, now, 14) + faded(past.filter { it.day == now.day }, now, 60) },
    Rule("fade 14 + mentioned today") { person, past, now -> faded(past, now, 14) + if (person in now.mentionedToday) 1.0 else 0.0 },
)

/** Goes through the journal from its first entry, asking each rule who it would have shown before the owner marked anyone. */
internal fun replayPeople(entries: List<ReplayEntry>): ReplayResult {
    val past = mutableMapOf<Long, MutableList<Past>>()
    val found = IntArray(RULES.size)
    val better = IntArray(RULES.size)
    val worse = IntArray(RULES.size)
    var asked = 0
    var firstTimes = 0
    var linked = 0
    var date: LocalDate? = null
    val mentionedToday = mutableSetOf<Long>()
    for (entry in entries.sortedBy { it.at }) {
        if (entry.date != date) mentionedToday.clear()
        date = entry.date
        linked += entry.with.count { it in entry.mentioned }
        val wanted = entry.with - entry.mentioned
        firstTimes += wanted.count { it !in past }
        val known = wanted.filter { it in past }
        if (known.isNotEmpty()) {
            asked += known.size
            val now = Now(entry.at, entry.date.dayOfWeek, mentionedToday)
            val lastSeen = past.keys.filter { it !in entry.mentioned }.sortedWith(compareByDescending<Long> { past.getValue(it).last().at }.thenBy { it })
            val shown = RULES.map { rule -> lastSeen.sortedByDescending { rule.score(it, past.getValue(it), now) }.take(SHOWN).toSet() }
            for (person in known) {
                shown.forEachIndexed { i, people ->
                    if (person in people) found[i]++
                    if (person in people && person !in shown[0]) better[i]++
                    if (person !in people && person in shown[0]) worse[i]++
                }
            }
        }
        entry.with.forEach { past.getOrPut(it) { mutableListOf() } += Past(entry.at, entry.date.dayOfWeek) }
        mentionedToday += entry.mentioned
    }
    return ReplayResult(asked, firstTimes, linked, RULES.mapIndexed { i, rule -> RuleResult(rule.name, found[i], better[i], worse[i]) })
}

/** Reads who was there and when, and only counts come out: no name, no text. Writes nothing. */
suspend fun replayPeople(db: LatticeDatabase): ReplayResult {
    val rows = db.backupDao()
    val with = rows.contacts().groupBy({ it.entryId }, { it.personId })
    val mentioned = rows.mentions().groupBy({ it.entryId }, { it.personId })
    return replayPeople(
        rows.entries().map {
            ReplayEntry(it.occurredAt, LocalDate.parse(it.localDate), with[it.id].orEmpty().toSet(), mentioned[it.id].orEmpty().toSet())
        },
    )
}
