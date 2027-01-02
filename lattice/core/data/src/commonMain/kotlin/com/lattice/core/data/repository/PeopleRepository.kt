package com.lattice.core.data.repository

import com.lattice.core.data.db.LatticeDatabase
import com.lattice.core.data.db.entities.EntryEntity
import com.lattice.core.data.db.entities.PersonEntity
import com.lattice.core.data.db.entities.PersonHandleEntity
import com.lattice.core.data.model.Nickname
import com.lattice.core.data.model.PersonPage
import com.lattice.core.data.model.PersonSummary
import com.lattice.core.data.time.AppClock
import com.lattice.core.data.tokens.FAMILY
import com.lattice.core.data.tokens.TokenParser
import com.lattice.core.data.tokens.namesOf
import com.lattice.core.data.util.AppError
import com.lattice.core.data.util.InputProblem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDate
import shared.base.result.DataResult

/**
 * People and their handles. A handle is lowercase letters, digits and `_` (what the token parser
 * can match) and belongs to one person; a rename keeps the old handle as a non-primary alias.
 * Creating or renaming links every earlier entry that mentions the new handle. `lastWith` comes
 * only from `entry_contacts`.
 */
@MustUseReturnValues
class PeopleRepository(
    private val db: LatticeDatabase,
    private val journal: JournalRepository,
    private val clock: AppClock,
) {
    private val dao = db.peopleDao()
    private val journalDao = db.journalDao()

    /** Everyone, archived included: by `lastWith` descending (never-contacted last), then by name. A [labelId] keeps only people holding that label. */
    fun people(labelId: Long? = null): Flow<List<PersonSummary>> = combine(dao.summaries(labelId), dao.nicknames()) { rows, handles ->
        val nicknames = handles.groupBy({ it.personId }) { Nickname(it.nickname.orEmpty(), it.handle) }
        rows.map { PersonSummary(it.id, it.displayName, it.handle, it.lastWith?.let(LocalDate::parse), it.archived, nicknames[it.id].orEmpty()) }
    }

    /** Creates a person with [handle] as the primary handle. Returns the new id. */
    suspend fun create(displayName: String, handle: String): DataResult<Long> = dataCall {
        val name = validName(displayName)
        val h = validHandle(handle)
        db.writeTransaction {
            if (dao.getHandle(h) != null) throw handleTaken(h)
            val id = dao.insertPerson(PersonEntity(displayName = name, createdAt = clock.now().toEpochMilliseconds()))
            dao.insertHandle(PersonHandleEntity(handle = h, personId = id, isPrimary = true))
            relinkMentions(h)
            id
        }
    }

    /**
     * Creates a person from a [name] found in the entries (#419), with a handle made from it: "Aunt Carol" is `@aunt_carol`,
     * and `@aunt_carol2` if somebody has that. "Mom" is kept as a nickname too, so it is found without its capital, and
     * stays one if the person is renamed.
     */
    suspend fun createFound(name: String): DataResult<Long> = dataCall {
        val shown = validName(name)
        val base = nicknameHandle(shown)
        if (base.isEmpty()) throw AppError.ValidationError.Refused(InputProblem.NICKNAME_BLANK)
        db.writeTransaction {
            var h = base
            var next = 2
            while (dao.getHandle(h) != null) h = base + next++
            val id = dao.insertPerson(PersonEntity(displayName = shown, createdAt = clock.now().toEpochMilliseconds()))
            dao.insertHandle(PersonHandleEntity(handle = h, personId = id, isPrimary = true, nickname = shown.takeIf { it.lowercase() in FAMILY }))
            relinkMentions(h)
            id
        }
    }

    /**
     * Renames the person and makes [newHandle] primary. The previous handles stay as aliases, so
     * old mentions keep resolving. Rejects a handle another person holds (primary or alias).
     */
    suspend fun rename(id: Long, displayName: String, newHandle: String): DataResult<Unit> = dataCall {
        val name = validName(displayName)
        val h = validHandle(newHandle)
        db.writeTransaction {
            val person = dao.getPerson(id) ?: throw AppError.DatabaseError.NotFound()
            val holder = dao.getHandle(h)
            if (holder != null && holder.personId != id) throw handleTaken(h)
            dao.updatePerson(person.copy(displayName = name))
            dao.clearPrimary(id)
            val row = PersonHandleEntity(handle = h, personId = id, isPrimary = true, nickname = holder?.nickname)
            // REPLACE only rewrites this person's own alias row; a new handle is a plain insert.
            if (holder == null) dao.insertHandle(row) else dao.replaceOwnHandle(row)
            relinkMentions(h)
        }
    }

    /**
     * Adds [name] as something the person is also called (#418). It gets a handle of its own, so it is refused when another
     * person holds that, and when it is a name they are found by anyway.
     */
    suspend fun addNickname(id: Long, name: String): DataResult<Unit> = dataCall {
        db.writeTransaction {
            val _ = writeNickname(id, name)
        }
    }

    /** Spells the nickname with [handle] as [name] from now on. Links made with the old one stay, as after [removeNickname]. */
    suspend fun changeNickname(id: Long, handle: String, name: String): DataResult<Unit> = dataCall {
        db.writeTransaction {
            val old = ownNickname(id, handle)
            if (writeNickname(id, name, editing = old.handle) != old.handle) dropNickname(old)
        }
    }

    /**
     * The nickname with [handle] is no longer looked for. Entries linked with it stay linked, and show the person's name;
     * with no such entry its handle is free again.
     */
    suspend fun removeNickname(id: Long, handle: String): DataResult<Unit> = dataCall {
        db.writeTransaction { dropNickname(ownNickname(id, handle)) }
    }

    /** Returns the handle it is linked with. [editing] is the handle of the nickname it replaces, if any. */
    private suspend fun writeNickname(id: Long, typed: String, editing: String? = null): String {
        val name = validName(typed).removePrefix("@").trim().split(whitespace).joinToString(" ")
        val h = nicknameHandle(name)
        if (h.isEmpty()) throw AppError.ValidationError.Refused(InputProblem.NICKNAME_BLANK)
        val person = dao.getPerson(id) ?: throw AppError.DatabaseError.NotFound()
        if (namesOf(person.displayName).any { it.equals(name, ignoreCase = true) }) throw AppError.ValidationError.Refused(InputProblem.NICKNAME_KNOWN)
        val holder = dao.getHandle(h)
        if (holder != null && holder.personId != id) throw handleTaken(h)
        // "M.O.M." has the handle of their "Mom", and must not replace it unasked.
        if (holder?.nickname != null && h != editing) throw AppError.ValidationError.Refused(InputProblem.NICKNAME_KNOWN)
        if (holder == null) {
            dao.insertHandle(PersonHandleEntity(handle = h, personId = id, isPrimary = false, nickname = name))
            relinkMentions(h)
        } else {
            dao.replaceOwnHandle(holder.copy(nickname = name))
        }
        return h
    }

    private suspend fun ownNickname(id: Long, handle: String): PersonHandleEntity =
        dao.getHandle(handle)?.takeIf { it.personId == id && it.nickname != null } ?: throw AppError.DatabaseError.NotFound()

    private suspend fun dropNickname(row: PersonHandleEntity) {
        if (row.isPrimary || entriesMentioning(row.handle, everySpelling = true).isNotEmpty()) {
            dao.replaceOwnHandle(row.copy(nickname = null))
        } else {
            val _ = dao.deleteHandle(row.handle)
        }
    }

    suspend fun setArchived(id: Long, archived: Boolean): DataResult<Unit> = dataCall {
        if (dao.setArchived(id, archived) == 0) throw AppError.DatabaseError.NotFound()
    }

    /**
     * Deletes the person, their handles, contacts, mention rows and photo (row and file). Entry
     * text is untouched, so their `@handle` stays in it as an unknown handle.
     */
    suspend fun delete(id: Long): DataResult<Unit> = dataCall {
        // The photo's name is read in the same locked transaction as the delete; its file goes
        // after the commit, and only if no row names it by then.
        val names = journalPhotoLock.withLock {
            db.writeTransaction {
                val names = listOfNotNull(db.photoDao().personPhoto(id)?.fileName)
                if (dao.deletePerson(id) == 0) throw AppError.DatabaseError.NotFound()
                names
            }
        }
        journal.deleteFilesQuietly(names)
    }

    /** The person's page, or null once they are deleted. */
    fun page(id: Long): Flow<PersonPage?> = combine(
        dao.personWithHandles(id),
        journalDao.withHistory(id),
        journalDao.mentionedIn(id),
    ) { person, withRows, mentionedRows ->
        if (person == null) return@combine null
        val withHistory = withRows.map(journal::toTimelineItem)
        PersonPage(
            person = person.person,
            handles = person.handles.sortedWith(compareBy({ !it.isPrimary }, { it.handle })),
            withHistory = withHistory,
            mentionedIn = mentionedRows.map(journal::toTimelineItem),
            lastWith = withHistory.maxOfOrNull { it.localDate },
        )
    }

    /**
     * Links every entry whose text mentions `@handle`. LIKE is a case-insensitive prefilter (ASCII
     * only, so a non-ASCII handle scans every entry with an `@`); each candidate is re-parsed and
     * only handles that resolve get a mention row. Never touches contacts. Call it inside a write
     * transaction.
     */
    private suspend fun relinkMentions(handle: String) {
        for (entry in entriesMentioning(handle)) journal.linkMentions(entry.id, setOf(handle))
    }

    /** [everySpelling]: also where a foreign sign is the letter's capital (the Kelvin sign for a K), which LIKE misses. */
    private suspend fun entriesMentioning(handle: String, everySpelling: Boolean = false): List<EntryEntity> {
        val pattern = if (!everySpelling && handle.all { it.code < 128 }) "%@" + escapeLike(handle) + "%" else "%@%"
        return journalDao.entriesWithTextLike(pattern).filter { handle in TokenParser.parse(it.text).people }
    }

    private fun escapeLike(s: String): String =
        s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

    private fun validName(displayName: String): String {
        val name = displayName.trim()
        if (name.isEmpty()) throw AppError.ValidationError.Refused(InputProblem.NAME_BLANK)
        return name
    }

    /** Trims, drops one leading `@` and lowercases; the rest must be letters, digits or `_`. */
    private fun validHandle(handle: String): String {
        val h = handle.trim().removePrefix("@").lowercase()
        if (h.isEmpty()) throw AppError.ValidationError.Refused(InputProblem.HANDLE_BLANK)
        if (!isTokenName(h)) {
            throw AppError.ValidationError.Refused(InputProblem.HANDLE_INVALID)
        }
        return h
    }

    /** "Aunt Nadi" is written `@aunt_nadi`; a mark no handle can have is left out, also one that lowercasing adds ("İ"). */
    private fun nicknameHandle(name: String): String =
        name.lowercase().map { if (it == ' ' || it == '-') '_' else it }.filter { it == '_' || isTokenName(it.toString()) }.joinToString("").trim('_')

    private val whitespace = Regex("\\s+")

    private fun handleTaken(h: String) = AppError.ValidationError.HandleTaken(h)
}
