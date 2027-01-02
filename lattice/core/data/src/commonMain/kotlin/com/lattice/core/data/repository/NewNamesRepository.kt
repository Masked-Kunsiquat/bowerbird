package com.lattice.core.data.repository

import com.lattice.core.data.db.LatticeDatabase
import com.lattice.core.data.db.entities.IgnoredNameEntity
import com.lattice.core.data.time.AppClock
import com.lattice.core.data.tokens.namesOf
import com.lattice.core.data.tokens.newNames
import com.lattice.core.data.tokens.renderTokens
import com.lattice.core.data.tokens.spaced
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate
import shared.base.result.DataResult

/** A [name] that stands in [entries] (newest first, never empty) and belongs to nobody yet. */
data class UnknownName(val name: String, val entries: List<NameInEntry>)

/**
 * The names in the journal that nobody was added for (#419), and the ones the owner said are no people. It only offers:
 * adding somebody is [PeopleRepository]'s, linking them [OldNamesRepository]'s.
 */
@MustUseReturnValues
class NewNamesRepository(
    db: LatticeDatabase,
    private val journal: JournalRepository,
    private val people: PeopleRepository,
    private val clock: AppClock,
    private val computeContext: CoroutineContext = Dispatchers.Default,
) {
    private val dao = db.peopleDao()
    private val journalDao = db.journalDao()

    /** The names in at least [least] entries, the most entries first. Archived people count as added. */
    fun unknown(least: Int = LEAST_ENTRIES): Flow<List<UnknownName>> = combine(
        journalDao.entryTexts().distinctUntilChanged(),
        people.people().distinctUntilChanged(),
        journal.handleNames().distinctUntilChanged(),
        dao.ignoredNames().distinctUntilChanged(),
    ) { entries, everyone, handles, ignored ->
        val known = HashSet<String>()
        ignored.mapTo(known) { it.key }
        handles.keys.mapTo(known) { spaced(it) }
        for (person in everyone) {
            namesOf(person.displayName).mapTo(known) { it.lowercase() }
            person.nicknames.mapTo(known) { it.name.lowercase() }
        }
        newNames(entries.map { it.text }, least) { it in known }.map { found ->
            UnknownName(
                found.name,
                found.places.map { place ->
                    val entry = entries[place.text]
                    val shown = renderTokens(entry.text, handles)
                    val (sentence, name) = sentenceAround(shown.text, shown.rawToShown[place.start], shown.rawToShown[place.end])
                    NameInEntry(entry.id, entry.createdAt, LocalDate.parse(entry.localDate), entry.text, sentence, name)
                },
            )
        }
    }
        .conflate()
        .flowOn(computeContext)

    /** The names that were ignored, as they were offered, the last one first. */
    fun ignored(): Flow<List<String>> = dao.ignoredNames().map { rows -> rows.map { it.name } }

    /** [name] is not a person: it isn't offered again until [bringBack]. */
    suspend fun ignore(name: String): DataResult<Unit> = dataCall {
        val _ = dao.ignoreName(IgnoredNameEntity(name.lowercase(), name, clock.now().toEpochMilliseconds()))
    }

    /** Offers [name] again, if it is still in the entries. */
    suspend fun bringBack(name: String): DataResult<Unit> = dataCall {
        val _ = dao.bringNameBack(name.lowercase())
    }
}

/** A name in fewer entries than this is not offered: it is mostly somebody met once, or no name. */
private const val LEAST_ENTRIES = 3
