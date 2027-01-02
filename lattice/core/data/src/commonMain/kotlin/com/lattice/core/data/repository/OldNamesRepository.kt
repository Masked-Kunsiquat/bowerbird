package com.lattice.core.data.repository

import com.lattice.core.data.db.LatticeDatabase
import com.lattice.core.data.db.dao.EntryTextRow
import com.lattice.core.data.db.entities.EntryEntity
import com.lattice.core.data.model.PersonSummary
import com.lattice.core.data.time.AppClock
import com.lattice.core.data.tokens.FoundName
import com.lattice.core.data.tokens.NameFinder
import com.lattice.core.data.tokens.TokenParser
import com.lattice.core.data.tokens.renderTokens
import com.lattice.core.data.util.AppError
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import shared.base.result.DataResult

/** The entries, newest first, that write out [person]'s name without linking it. Never empty. */
data class NamedPerson(val person: PersonSummary, val entries: List<NameInEntry>)

/**
 * One entry's first mention of a person by name: the [sentence] it stands in, as shown, and where the [name] is in it.
 * [text] is the whole entry this was read from: a link is made only while the entry still says that.
 */
data class NameInEntry(val entryId: Long, val createdAt: Long, val date: LocalDate, val text: String, val sentence: String, val name: IntRange)

/** What [OldNamesRepository.link] changed, for its undo. */
data class LinkedNames(val texts: List<LinkedText>)

/** Entry [entryId]'s text [before] a name in it became a handle, and [after]. */
data class LinkedText(val entryId: Long, val before: String, val after: String)

/**
 * The names already written in the journal that could be links (#48): the offer of #38, for entries saved before.
 * Linking writes the person's `@handle` over the name in the text, as editing the entry would. It is a mention, never contact.
 */
@MustUseReturnValues
class OldNamesRepository(
    private val db: LatticeDatabase,
    private val journal: JournalRepository,
    private val people: PeopleRepository,
    private val clock: AppClock,
    private val computeContext: CoroutineContext = Dispatchers.Default,
) {
    private val dao = db.journalDao()

    /** Everyone an entry names without a link, the most entries first. An entry that only says "Sam" is under every Sam. */
    fun named(): Flow<List<NamedPerson>> = combine(
        dao.entryTexts().distinctUntilChanged(),
        people.people().distinctUntilChanged(),
        journal.handleNames().distinctUntilChanged(),
    ) { entries, everyone, names -> named(entries, NameFinder(everyone), names) }
        .conflate()
        .flowOn(computeContext)

    /**
     * The entries where [personId] stands as [name] without a link. [named] shows an entry by the first name in it, which
     * may be another one of theirs.
     */
    fun namedAs(personId: Long, name: String): Flow<List<NameInEntry>> = combine(
        dao.entryTexts().distinctUntilChanged(),
        people.people().distinctUntilChanged(),
        journal.handleNames().distinctUntilChanged(),
    ) { entries, everyone, names ->
        named(entries, NameFinder(everyone), names) { text, found -> text.substring(found.start, found.end).equals(name, ignoreCase = true) }
            .firstOrNull { it.person.id == personId }?.entries.orEmpty()
    }
        .conflate()
        .flowOn(computeContext)

    private fun named(
        entries: List<EntryTextRow>,
        finder: NameFinder,
        names: Map<String, String>,
        counts: (text: String, FoundName) -> Boolean = { _, _ -> true },
    ): List<NamedPerson> {
        val byPerson = LinkedHashMap<Long, Pair<PersonSummary, MutableList<NameInEntry>>>()
        for (entry in entries) {
            val inThisEntry = HashSet<Long>()
            val shown by lazy(LazyThreadSafetyMode.NONE) { renderTokens(entry.text, names) }
            for (found in finder.unlinked(entry.text, names)) {
                if (!counts(entry.text, found)) continue
                val line by lazy(LazyThreadSafetyMode.NONE) { sentenceAround(shown.text, shown.rawToShown[found.start], shown.rawToShown[found.end]) }
                for (person in found.people) {
                    if (!inThisEntry.add(person.id) || found.linkedIn(entry.text, person) == null) continue
                    byPerson.getOrPut(person.id) { person to mutableListOf() }.second +=
                        NameInEntry(entry.id, entry.createdAt, LocalDate.parse(entry.localDate), entry.text, line.first, line.second)
                }
            }
        }
        return byPerson.values.map { (person, found) -> NamedPerson(person, found) }
            .sortedWith(compareBy({ -it.entries.size }, { it.person.displayName.lowercase() }, { it.person.id }))
    }

    /**
     * Links [personId] in each of [entries], where their name first stands, in one transaction. An entry that is gone, or
     * whose text is no longer the one that was shown, is left alone and is not in the answer.
     */
    suspend fun link(personId: Long, entries: Collection<NameInEntry>): DataResult<LinkedNames> = onCompute {
        val everyone = people.people().first()
        val names = journal.handleNames().first()
        val person = everyone.firstOrNull { it.id == personId } ?: throw AppError.DatabaseError.NotFound()
        val finder = NameFinder(everyone)
        db.writeTransaction {
            if (db.peopleDao().getPerson(personId) == null) throw AppError.DatabaseError.NotFound()
            LinkedNames(
                entries.distinctBy { it.entryId }.mapNotNull { shown ->
                    val entry = dao.getEntry(shown.entryId)?.takeIf { it.text == shown.text } ?: return@mapNotNull null
                    val found = finder.unlinked(entry.text, names).firstOrNull { name -> name.people.any { it.id == personId } } ?: return@mapNotNull null
                    // A nickname may have been removed since, and its handle be somebody else's by now.
                    val handle = found.handleFor(person, entry.text).lowercase()
                    if (db.peopleDao().getHandle(handle)?.personId != personId) return@mapNotNull null
                    val after = found.linkedIn(entry.text, person) ?: return@mapNotNull null
                    write(entry, after)
                    LinkedText(entry.id, entry.text, after)
                },
            )
        }
    }

    /** Puts the texts back as they were before [link], except in an entry that was changed since. Returns how many it put back. */
    suspend fun undo(linked: LinkedNames): DataResult<Int> = onCompute {
        db.writeTransaction {
            linked.texts.count { (id, before, after) ->
                val entry = dao.getEntry(id)?.takeIf { it.text == after }
                if (entry != null) write(entry, before)
                entry != null
            }
        }
    }

    /** The reading of the texts between the database's steps is work too: never on the caller's main thread. */
    private suspend fun <T> onCompute(block: suspend () -> T): DataResult<T> = withContext(computeContext) { dataCall(block) }

    /** Changes only the text of [entry], and what is derived from it. Inside a write transaction. */
    private suspend fun write(entry: EntryEntity, text: String) {
        dao.updateEntry(entry.copy(text = text, updatedAt = clock.now().toEpochMilliseconds()))
        journal.rebuildTextRows(entry.id, text)
    }
}

/** How much of a long sentence is shown before and after the name. */
private const val BEFORE = 80
private const val AFTER = 120

/** The sentence of [text] that holds [start] until [end], and where that stands in it. A long one is cut between words, with an "…". */
internal fun sentenceAround(text: String, start: Int, end: Int): Pair<String, IntRange> {
    fun endsSentence(at: Int) = text[at] == '\n' || (text[at] in ".!?" && text.getOrNull(at + 1)?.isWhitespace() != false)
    var from = start
    while (from > 0 && !endsSentence(from - 1)) from--
    while (from < start && text[from].isWhitespace()) from++
    var until = end
    while (until < text.length && !endsSentence(until)) until++
    if (until < text.length && text[until] != '\n') until++
    while (until > end && text[until - 1].isWhitespace()) until--

    var lead = ""
    if (start - from > BEFORE) {
        val space = (start - BEFORE until start).firstOrNull { text[it].isWhitespace() }
        if (space != null) {
            from = space + 1
            lead = "…"
        }
    }
    var tail = ""
    if (until - end > AFTER) {
        val space = (end + AFTER downTo end).firstOrNull { text[it].isWhitespace() }
        if (space != null) {
            until = space
            tail = "…"
        }
    }
    val at = lead.length + start - from
    return lead + text.substring(from, until) + tail to (at until at + end - start)
}
