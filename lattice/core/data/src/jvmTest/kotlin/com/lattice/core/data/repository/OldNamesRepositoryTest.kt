package com.lattice.core.data.repository

import com.lattice.core.data.db.EntryKind
import com.lattice.core.data.model.EntryDraft
import com.lattice.core.data.model.WithPerson
import com.lattice.core.data.mood.Mood
import com.lattice.core.data.search.SearchFilter
import com.lattice.core.data.search.SearchRepository
import com.lattice.core.data.util.AppError
import com.lattice.core.data.util.DataResult
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

/** Invented people and entries. */
class OldNamesRepositoryTest {
    private lateinit var f: RepoFixture
    private lateinit var names: OldNamesRepository
    private var mira = 0L

    @BeforeTest fun setUp() = runTest {
        f = RepoFixture()
        names = OldNamesRepository(f.db, f.journal, f.people, f.clock)
        mira = ok(f.people.create("Mira Calder", "mira"))
    }

    @AfterTest fun tearDown() = f.close()

    private suspend fun entry(text: String, daysAgo: Int = 0, mood: Mood? = null): Long =
        ok(f.journal.saveEntry(null, EntryDraft(text, mood, NOON - daysAgo.days)))

    private suspend fun text(id: Long) = f.journal.item(id).first()!!.text

    /** Who is listed, with the sentence of each entry, the name in brackets. */
    private suspend fun listed() = names.named().first().associate { named ->
        named.person.displayName to named.entries.map { it.sentence.replaceRange(it.name, "[${it.sentence.substring(it.name)}]") }
    }

    @Test fun anEntryThatNamesSomeoneIsListedOnceNewestFirst() = runTest {
        entry("Rain all day.\nCoffee with Mira. Mira paid.", daysAgo = 3)
        entry("Mira Calder called!", daysAgo = 1)
        entry("Lunch with @mira, and Mira was late.")
        entry("Nobody here.")
        entry("")
        assertEquals(mapOf("Mira Calder" to listOf("[Mira Calder] called!", "Coffee with [Mira].")), listed())
    }

    @Test fun tokensInTheSentenceShowAsTheTimelineShowsThem() = runTest {
        ok(f.people.create("Elsie Calder", "elsie"))
        entry("Met @elsie at ~market_square with Mira")
        assertEquals(mapOf("Mira Calder" to listOf("Met Elsie Calder at market square with [Mira]")), listed())
    }

    @Test fun whoHasTheMostEntriesComesFirst() = runTest {
        ok(f.people.create("Zed", "zed"))
        entry("Zed and Mira")
        entry("Zed again")
        assertEquals(listOf("Zed", "Mira Calder"), names.named().first().map { it.person.displayName })
    }

    @Test fun linkingWritesTheHandleAndAMentionButNeverContact() = runTest {
        val id = entry("Mira's garden. Mira was home. #coffee(2)", daysAgo = 2, mood = Mood(0.5, null))
        val before = f.db.journalDao().getEntry(id)!!
        assertEquals(LinkedNames(listOf(LinkedText(id, before.text, "@mira's garden. Mira was home. #coffee(2)"))), ok(names.link(mira, listOf(id))))

        val item = f.journal.item(id).first()!!
        assertEquals("@mira's garden. Mira was home. #coffee(2)", item.text)
        assertEquals(listOf(mira), item.mentioned.map { it.id })
        assertTrue(item.withPeople.isEmpty())
        assertEquals(listOf(2.0), item.trackers.map { it.value })
        assertEquals(before.copy(text = item.text), f.db.journalDao().getEntry(id))
        assertEquals(emptyMap(), listed())
        val found = ok(SearchRepository(f.db, f.journal).search(SearchFilter(text = "garden"), 10, 0))
        assertEquals(listOf(id), found.map { it.id })
    }

    @Test fun whoAnEntryWasWithAndACheckInsKindAreKept() = runTest {
        val id = ok(f.journal.saveEntry(null, EntryDraft("Mira", Mood(0.5, null), NOON, with = listOf(WithPerson(mira, null)))))
        f.db.journalDao().updateEntry(f.db.journalDao().getEntry(id)!!.copy(kind = EntryKind.CHECKIN))
        val linked = ok(names.link(mira, listOf(id)))
        assertEquals(listOf(mira), f.journal.item(id).first()!!.withPeople.map { it.id })
        assertEquals(EntryKind.CHECKIN, f.db.journalDao().getEntry(id)!!.kind)
        assertEquals(1, ok(names.undo(linked)))
        assertEquals(listOf(mira), f.journal.item(id).first()!!.withPeople.map { it.id })
    }

    @Test fun undoPutsTheTextsBackAndDropsTheMention() = runTest {
        val a = entry("Tea with Mira")
        val b = entry("Mira called")
        val linked = ok(names.link(mira, listOf(a, b)))
        assertEquals(listOf("Tea with @mira", "@mira called"), listOf(text(a), text(b)))
        assertEquals(2, ok(names.undo(linked)))
        assertEquals(listOf("Tea with Mira", "Mira called"), listOf(text(a), text(b)))
        assertTrue(f.people.page(mira).first()!!.mentionedIn.isEmpty())
    }

    @Test fun undoLeavesAnEntryThatWasEditedOrDeletedSince() = runTest {
        val edited = entry("Tea with Mira")
        val deleted = entry("Mira called")
        val linked = ok(names.link(mira, listOf(edited, deleted)))
        ok(f.journal.saveEntry(edited, EntryDraft("Tea with @mira and cake", null)))
        ok(f.journal.delete(deleted))
        assertEquals(0, ok(names.undo(linked)))
        assertEquals("Tea with @mira and cake", text(edited))
    }

    @Test fun anEntryWithoutTheNameIsNotTouched() = runTest {
        val other = entry("Nobody here")
        val linkedAlready = entry("@mira and Mira")
        assertEquals(LinkedNames(emptyList()), ok(names.link(mira, listOf(other, linkedAlready, 999))))
        assertEquals("@mira and Mira", text(linkedAlready))
    }

    @Test fun aSharedNameIsUnderBothUntilOneIsLinked() = runTest {
        val lee = ok(f.people.create("Sam Lee", "samlee"))
        ok(f.people.create("Sam Jones", "samj"))
        val shared = entry("Sam came over")
        entry("Sam Jones came over")
        assertEquals(mapOf("Sam Jones" to 2, "Sam Lee" to 1), names.named().first().associate { it.person.displayName to it.entries.size })
        ok(names.link(lee, listOf(shared)))
        assertEquals("@samlee came over", text(shared))
        assertEquals(mapOf("Sam Jones" to listOf("[Sam Jones] came over")), listed())
    }

    @Test fun aDeletedPersonIsNotFound() = runTest {
        val id = entry("Mira")
        ok(f.people.delete(mira))
        assertIs<AppError.DatabaseError.NotFound>(assertIs<DataResult.Error>(names.link(mira, listOf(id))).throwable)
        assertEquals("Mira", text(id))
    }

    @Test fun aLongSentenceIsCutBetweenWordsAroundTheName() {
        val text = "word ".repeat(60) + "Mira " + "more ".repeat(60).trim()
        val start = text.indexOf("Mira")
        val (sentence, name) = sentenceAround(text, start, start + 4)
        assertEquals("Mira", sentence.substring(name))
        assertTrue(sentence.startsWith("…word ") && sentence.endsWith(" more…"), sentence)
        assertTrue(sentence.length < 220, "${sentence.length}")
    }

    @Test fun theSentenceEndsAtItsOwnMarkOrLine() {
        fun around(text: String) = sentenceAround(text, text.indexOf("Mira"), text.indexOf("Mira") + 4).let { (s, n) -> s to s.substring(n) }
        assertEquals("Is Mira 2.5 hours late?" to "Mira", around("Hm. Is Mira 2.5 hours late? Yes."))
        assertEquals("Mira" to "Mira", around("One\n  Mira  \nTwo"))
        assertEquals("Mira" to "Mira", around("Mira"))
    }
}
