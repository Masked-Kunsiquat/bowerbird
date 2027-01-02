package com.lattice.core.data.search

import com.lattice.core.data.db.LatticeDatabase
import com.lattice.core.data.db.dao.EntryTextRow
import com.lattice.core.data.model.TimelineItem
import com.lattice.core.data.repository.JournalRepository
import com.lattice.core.data.repository.dataCall
import com.lattice.core.data.repository.readTransaction
import com.lattice.core.data.repository.writeTransaction
import com.lattice.core.data.tokens.renderTokens
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import shared.base.result.DataResult
import shared.meaning.MEANING_SIZE
import shared.meaning.SharedTextModel
import shared.meaning.closeness
import shared.meaning.fromBytes
import shared.meaning.partsOf
import shared.meaning.toBytes

/** An entry close in meaning to what was typed. [part] is its closest part, in the text as it is shown (`renderTokens`). */
data class RelatedEntry(val item: TimelineItem, val part: IntRange)

/** How many of the [total] entries with a text are ready to be found by meaning. */
data class MeaningProgress(val ready: Int, val total: Int) {
    val isDone: Boolean get() = ready == total
}

/**
 * Finds entries by what they mean (#73), on the phone. Entries are read once in the background ([readNew]), and again when
 * their text or the name of somebody in it changes. Never logs a text, a question or a result.
 */
@MustUseReturnValues
class MeaningRepository(
    private val db: LatticeDatabase,
    private val journal: JournalRepository,
    private val model: SharedTextModel,
    private val computeContext: CoroutineContext = Dispatchers.Default,
) {
    private val dao = db.meaningDao()
    private val searchDao = db.searchDao()
    private val journalDao = db.journalDao()

    /** Another way to cut a text into parts is another version: the numbers are in the order of its parts. */
    private val version = "${model.id}/parts-1"

    private class Unread(val id: Long, val text: String, val hash: Long)

    private class State(val unread: List<Unread>, val total: Int)

    private fun state(): Flow<State> = combine(
        journalDao.entryTexts().distinctUntilChanged(),
        journal.handleNames().distinctUntilChanged(),
        dao.read(version).distinctUntilChanged(),
    ) { entries, names, read ->
        val hashes = read.associate { it.entryId to it.textHash }
        State(entries.mapNotNull { unread(it, names, hashes) }, entries.size)
    }.conflate().flowOn(computeContext)

    private fun unread(entry: EntryTextRow, names: Map<String, String>, read: Map<Long, Long>): Unread? {
        val shown = renderTokens(entry.text, names).text
        val hash = hashOf(shown)
        return if (read[entry.id] == hash) null else Unread(entry.id, shown, hash)
    }

    fun progress(): Flow<MeaningProgress> = state().map { MeaningProgress(it.total - it.unread.size, it.total) }.distinctUntilChanged()

    /** Reads every entry that isn't ready, the newest first, until none is left. What is read stays, also when this is stopped. */
    suspend fun readNew(): DataResult<Unit> = dataCall {
        var unread = state().first().unread
        if (unread.isEmpty()) return@dataCall
        model.use { open ->
            while (unread.isNotEmpty()) {
                for (batch in unread.chunked(WRITE_TOGETHER)) {
                    val numbers = batch.map { entry ->
                        val parts = partsOf(entry.text).map { toBytes(open.read(entry.text.substring(it))) }
                        ByteArray(parts.size * PART_BYTES).also { all -> parts.forEachIndexed { i, part -> part.copyInto(all, i * PART_BYTES) } }
                    }
                    db.writeTransaction { batch.forEachIndexed { i, entry -> dao.put(entry.id, version, entry.hash, numbers[i]) } }
                }
                // What was written or changed meanwhile.
                unread = state().first().unread
            }
        }
    }

    /**
     * The entries closest in meaning to the filter's text, the closest first, out of those the rest of the filter lets through.
     * None of them has the typed words: [SearchRepository.search] finds those, and with [ENOUGH_WITH_WORDS] of them this finds
     * nothing. Entries that aren't ready yet are left out, and of entries with the same text only one is given.
     */
    suspend fun related(filter: SearchFilter, most: Int = MOST_RELATED): DataResult<List<RelatedEntry>> = dataCall {
        if (searchTerms(filter.text).isEmpty()) return@dataCall emptyList()
        val candidates = candidates(filter)
        if (candidates.isEmpty()) return@dataCall emptyList()
        val question = model.use { it.read(filter.text.trim()) }
        val names = journal.handleNames().first()
        withContext(computeContext) {
            val closest = closest(question, candidates)
            val found = mutableListOf<RelatedEntry>()
            val texts = HashSet<String>()
            for (some in closest.chunked(READ_TOGETHER)) {
                val items = searchDao.items(some.map { it.entryId }).associateBy { it.entry.id }
                for (close in some) {
                    val entry = items[close.entryId] ?: continue
                    val shown = renderTokens(entry.entry.text, names).text
                    // Changed since it was read: its numbers are about another text.
                    if (hashOf(shown) != close.textHash) continue
                    val part = partsOf(shown).getOrNull(close.part) ?: continue
                    // "Tired" on thirty days would take every place: the newest stands for all of them.
                    if (texts.add(shown.trim().lowercase())) found += RelatedEntry(journal.toTimelineItem(entry), part)
                    if (found.size == most) return@withContext found
                }
            }
            found
        }
    }

    private suspend fun candidates(filter: SearchFilter): Set<Long> = db.readTransaction {
        val people = nameMatches(filter.text, searchDao.peopleNames().map { it.id to it.name })
        val withWords = searchDao.ids(buildSearchQuery(filter, Int.MAX_VALUE, 0, people)).toSet()
        if (withWords.size >= ENOUGH_WITH_WORDS) return@readTransaction emptySet()
        searchDao.ids(buildSearchQuery(filter.copy(text = ""), Int.MAX_VALUE, 0)).toSet() - withWords
    }

    private class Close(val entryId: Long, val textHash: Long, val part: Int, val closeness: Float)

    /** Each candidate that was read, by its closest part. */
    private suspend fun closest(question: FloatArray, candidates: Set<Long>): List<Close> {
        val all = mutableListOf<Close>()
        var after = Long.MIN_VALUE
        while (true) {
            val page = dao.page(version, after, PAGE)
            for (entry in page) {
                if (entry.entryId !in candidates) continue
                var best: Close? = null
                for (part in 0 until entry.numbers.size / PART_BYTES) {
                    val numbers = fromBytes(entry.numbers.copyOfRange(part * PART_BYTES, (part + 1) * PART_BYTES)) ?: continue
                    val close = closeness(question, numbers)
                    if (best == null || close > best.closeness) best = Close(entry.entryId, entry.textHash, part, close)
                }
                best?.let { all += it }
            }
            if (page.size < PAGE) break
            after = page.last().entryId
        }
        return all.sortedWith(compareByDescending<Close> { it.closeness }.thenByDescending { it.entryId })
    }
}

/** From this many entries with the typed words on, related ones would only be in the way. */
const val ENOUGH_WITH_WORDS = 10

private const val MOST_RELATED = 5
private const val PART_BYTES = MEANING_SIZE * Float.SIZE_BYTES
private const val WRITE_TOGETHER = 10
private const val READ_TOGETHER = 10
private const val PAGE = 200

/** FNV-1a, 64 bits: tells a changed text from the one that was read. */
private fun hashOf(text: String): Long {
    var hash = -0x340d631b7bdddcdbL
    for (c in text) hash = (hash xor c.code.toLong()) * 0x100000001b3L
    return hash
}
