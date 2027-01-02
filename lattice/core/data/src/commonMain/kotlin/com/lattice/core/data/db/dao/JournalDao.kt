package com.lattice.core.data.db.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.lattice.core.data.db.ContactMode
import com.lattice.core.data.db.entities.EntryContactEntity
import com.lattice.core.data.db.entities.EntryContextEntity
import com.lattice.core.data.db.entities.EntryEntity
import com.lattice.core.data.db.entities.EntryMentionEntity
import com.lattice.core.data.db.entities.EntryWithRelations
import com.lattice.core.data.db.entities.TrackerEventEntity
import kotlinx.coroutines.flow.Flow

/** One tracker event and when its entry happened, for a day's totals. */
data class DayEventRow(
    @ColumnInfo(name = "tracker_id") val trackerId: Long,
    val value: Double?,
)

/** The day an entry is for, and when it was written. */
data class WrittenRow(@ColumnInfo(name = "local_date") val localDate: String, @ColumnInfo(name = "created_at") val createdAt: Long)

/** An entry's text and date, without its relations. */
data class EntryTextRow(
    val id: Long,
    @ColumnInfo(name = "local_date") val localDate: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    val text: String,
)

/** A handle and its person's name, for showing tokens as names (#129). */
data class HandleNameRow(val handle: String, val name: String, val nickname: String?, @ColumnInfo(name = "person_id") val personId: Long)

/** One contact of an entry and the mode written with it (#164). */
data class ContactModeRow(
    @ColumnInfo(name = "person_id") val personId: Long,
    val mode: ContactMode?,
)

/** A tracker tapped in one check-in, for the save moment's run (#125). */
data class TappedTrackerRow(
    val id: Long,
    val emoji: String,
    val label: String,
    @ColumnInfo(name = "board_order") val boardOrder: Int,
)

@Dao
interface JournalDao {
    /** The newest `local_date` of any entry but [id] dated on or before [localDate]. */
    @Query("SELECT MAX(local_date) FROM entries WHERE id != :id AND local_date <= :localDate")
    suspend fun previousDate(id: Long, localDate: String): String?

    /** The trackers tapped (not written as a #tag) in entry [entryId]. */
    @Query(
        "SELECT DISTINCT t.id, t.emoji, t.label, t.board_order FROM tracker_events ev " +
            "JOIN trackers t ON t.id = ev.tracker_id WHERE ev.entry_id = :entryId AND ev.source = 'tap'",
    )
    suspend fun tappedTrackers(entryId: Long): List<TappedTrackerRow>

    /** The days (`local_date`, newest first) on or before [upTo] with any event of [trackerId]. */
    @Query(
        "SELECT DISTINCT en.local_date FROM tracker_events ev JOIN entries en ON en.id = ev.entry_id " +
            "WHERE ev.tracker_id = :trackerId AND en.local_date <= :upTo ORDER BY en.local_date DESC",
    )
    suspend fun trackerDates(trackerId: Long, upTo: String): List<String>

    /** How many entries are dated [from] to [to], both included. */
    @Query("SELECT COUNT(*) FROM entries WHERE local_date BETWEEN :from AND :to")
    suspend fun countBetween(from: String, to: String): Int

    /** Every tracker event on entries dated [localDate] (`yyyy-MM-dd`), oldest entry first. */
    @Query(
        "SELECT ev.tracker_id, ev.value FROM tracker_events ev JOIN entries en ON en.id = ev.entry_id " +
            "WHERE en.local_date = :localDate ORDER BY en.occurred_at, en.id, ev.id",
    )
    fun eventsOnDate(localDate: String): Flow<List<DayEventRow>>

    /** Entries created at or after [sinceMs], newest first. */
    @Query("SELECT * FROM entries WHERE created_at >= :sinceMs ORDER BY id DESC")
    suspend fun createdSince(sinceMs: Long): List<EntryEntity>

    /** In the order they were written. */
    @Query("SELECT local_date, created_at FROM entries WHERE created_at >= :sinceMs ORDER BY created_at")
    suspend fun writtenSince(sinceMs: Long): List<WrittenRow>

    @Insert
    suspend fun insertEntry(entry: EntryEntity): Long

    @Query("SELECT COUNT(*) FROM entries WHERE occurred_at IN (:epochMs)")
    suspend fun countAt(epochMs: List<Long>): Int

    @Query("SELECT * FROM entries WHERE id = :id")
    suspend fun getEntry(id: Long): EntryEntity?

    @Update
    suspend fun updateEntry(entry: EntryEntity)

    /** Returns the number of rows deleted. Events, contacts, mentions and contexts cascade. */
    @Query("DELETE FROM entries WHERE id = :id")
    suspend fun deleteEntry(id: Long): Int

    @Query("SELECT COUNT(*) FROM entries WHERE local_date = :localDate")
    suspend fun countOnDate(localDate: String): Int

    @Insert
    suspend fun insertEvents(events: List<TrackerEventEntity>)

    @Query("DELETE FROM tracker_events WHERE entry_id = :entryId AND source = 'text'")
    suspend fun deleteTextEvents(entryId: Long)

    /** The entry's own taps; events derived from its text are left to the text rebuild. */
    @Query("DELETE FROM tracker_events WHERE entry_id = :entryId AND source = 'tap'")
    suspend fun deleteTapEvents(entryId: Long)

    /** The entry's explicit "with" rows; a mention is never here. */
    @Query("DELETE FROM entry_contacts WHERE entry_id = :entryId")
    suspend fun deleteContacts(entryId: Long)

    /** Only while it still says [mode]: what was said since stays. */
    @Query("DELETE FROM entry_contacts WHERE entry_id = :entryId AND person_id = :personId AND mode IS :mode")
    suspend fun deleteContact(entryId: Long, personId: Long, mode: ContactMode?): Int

    /** -1 when the entry already was with them. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertContact(contact: EntryContactEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertContacts(contacts: List<EntryContactEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMentions(mentions: List<EntryMentionEntity>)

    @Query("DELETE FROM entry_mentions WHERE entry_id = :entryId")
    suspend fun deleteMentions(entryId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertContexts(contexts: List<EntryContextEntity>)

    @Query("DELETE FROM entry_contexts WHERE entry_id = :entryId")
    suspend fun deleteContexts(entryId: Long)

    /** Entries whose text matches [pattern] (a LIKE pattern escaped with `\`). */
    @Query("SELECT * FROM entries WHERE text LIKE :pattern ESCAPE '\\'")
    suspend fun entriesWithTextLike(pattern: String): List<EntryEntity>

    @Transaction
    @Query("SELECT * FROM entries ORDER BY occurred_at DESC, id DESC")
    fun timeline(): Flow<List<EntryWithRelations>>

    /** Every entry with a text, newest first. */
    @Query("SELECT id, local_date, created_at, text FROM entries WHERE text != '' ORDER BY occurred_at DESC, id DESC")
    fun entryTexts(): Flow<List<EntryTextRow>>

    /** Every handle (aliases too) with its person's name, archived people included. */
    @Query(
        "SELECT h.handle AS handle, p.display_name AS name, h.nickname AS nickname, p.id AS person_id FROM person_handles h JOIN people p ON p.id = h.person_id",
    )
    fun handleNames(): Flow<List<HandleNameRow>>

    /** Each person this entry was "with" and the mode written with it; a mention is never here. */
    @Query("SELECT person_id, mode FROM entry_contacts WHERE entry_id = :entryId")
    fun contactModes(entryId: Long): Flow<List<ContactModeRow>>

    @Transaction
    @Query("SELECT * FROM entries WHERE id = :id")
    fun item(id: Long): Flow<EntryWithRelations?>

    @Transaction
    @Query(
        "SELECT * FROM entries WHERE id IN (SELECT entry_id FROM entry_contacts WHERE person_id = :personId) " +
            "ORDER BY occurred_at DESC, id DESC",
    )
    fun withHistory(personId: Long): Flow<List<EntryWithRelations>>

    @Transaction
    @Query(
        "SELECT * FROM entries WHERE id IN (SELECT entry_id FROM entry_mentions WHERE person_id = :personId) " +
            "ORDER BY occurred_at DESC, id DESC",
    )
    fun mentionedIn(personId: Long): Flow<List<EntryWithRelations>>
}
