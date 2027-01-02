package com.lattice.core.data.repository

import com.lattice.core.data.db.EntryKind
import com.lattice.core.data.model.EntryDraft
import com.lattice.core.data.model.WithPerson
import com.lattice.core.data.mood.Mood
import com.lattice.core.data.search.SearchFilter
import com.lattice.core.data.search.SearchRepository
import com.lattice.core.data.tokens.renderTokens
import com.lattice.core.data.util.AppError
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import shared.base.result.DataResult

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

    /** Links [person] in these entries as they are now. */
    private suspend fun link(person: Long, vararg ids: Long) = names.link(
        person,
        ids.map { id -> f.db.journalDao().getEntry(id).let { NameInEntry(id, 0, LocalDate(2026, 12, 4), it?.text.orEmpty(), "", 0..0) } },
    )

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
        assertEquals(LinkedNames(listOf(LinkedText(id, before.text, "@mira's garden. Mira was home. #coffee(2)"))), ok(link(mira, id)))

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
        val linked = ok(link(mira, id))
        assertEquals(listOf(mira), f.journal.item(id).first()!!.withPeople.map { it.id })
        assertEquals(EntryKind.CHECKIN, f.db.journalDao().getEntry(id)!!.kind)
        assertEquals(1, ok(names.undo(linked)))
        assertEquals(listOf(mira), f.journal.item(id).first()!!.withPeople.map { it.id })
    }

    @Test fun undoPutsTheTextsBackAndDropsTheMention() = runTest {
        val a = entry("Tea with Mira")
        val b = entry("Mira called")
        val linked = ok(link(mira, a, b))
        assertEquals(listOf("Tea with @mira", "@mira called"), listOf(text(a), text(b)))
        assertEquals(2, ok(names.undo(linked)))
        assertEquals(listOf("Tea with Mira", "Mira called"), listOf(text(a), text(b)))
        assertTrue(f.people.page(mira).first()!!.mentionedIn.isEmpty())
    }

    @Test fun undoLeavesAnEntryThatWasEditedOrDeletedSince() = runTest {
        val edited = entry("Tea with Mira")
        val deleted = entry("Mira called")
        val linked = ok(link(mira, edited, deleted))
        ok(f.journal.saveEntry(edited, EntryDraft("Tea with @mira and cake", null)))
        ok(f.journal.delete(deleted))
        assertEquals(0, ok(names.undo(linked)))
        assertEquals("Tea with @mira and cake", text(edited))
    }

    @Test fun anEntryWithoutTheNameIsNotTouched() = runTest {
        val other = entry("Nobody here")
        val linkedAlready = entry("@mira and Mira")
        assertEquals(LinkedNames(emptyList()), ok(link(mira, other, linkedAlready, 999)))
        assertEquals("@mira and Mira", text(linkedAlready))
    }

    @Test fun anEntryThatChangedSinceItWasShownIsNotTouched() = runTest {
        val id = entry("Talked to Mira at lunch.")
        val shown = names.named().first().single().entries
        ok(f.journal.saveEntry(id, EntryDraft("Mira (the dentist) emailed. Lunch alone.", null)))
        assertEquals(LinkedNames(emptyList()), ok(names.link(mira, shown)))
        assertEquals("Mira (the dentist) emailed. Lunch alone.", text(id))
    }

    /** The quote that lets "#coffee" be a tracker is part of this name: linking would lose it. */
    @Test fun aLinkThatWouldBreakTheTokenAfterItIsNeitherOfferedNorMade() = runTest {
        val odd = ok(f.people.create("Zed'", "zed"))
        val id = entry("Saw Zed'#coffee(2)")
        assertEquals(emptyMap(), listed())
        assertEquals(LinkedNames(emptyList()), ok(link(odd, id)))
        assertEquals(1, f.journal.item(id).first()!!.trackers.size)
    }

    @Test fun aSharedNameIsUnderBothUntilOneIsLinked() = runTest {
        val lee = ok(f.people.create("Sam Lee", "samlee"))
        ok(f.people.create("Sam Jones", "samj"))
        val shared = entry("Sam came over")
        entry("Sam Jones came over")
        assertEquals(mapOf("Sam Jones" to 2, "Sam Lee" to 1), names.named().first().associate { it.person.displayName to it.entries.size })
        ok(link(lee, shared))
        assertEquals("@samlee came over", text(shared))
        assertEquals(mapOf("Sam Jones" to listOf("[Sam Jones] came over")), listed())
    }

    @Test fun aDeletedPersonIsNotFound() = runTest {
        val id = entry("Mira")
        ok(f.people.delete(mira))
        assertIs<AppError.DatabaseError.NotFound>(assertIs<DataResult.Error>(link(mira, id)).throwable)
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

    @Test fun aNicknameIsFoundEitherWayAndItsWordStays() = runTest {
        ok(f.people.addNickname(mira, "Mom"))
        ok(f.people.addNickname(mira, "Aunt Mi"))
        val big = entry("Mom called about the garden")
        val small = entry("dinner at my mom's, then home", daysAgo = 1)
        val two = entry("aunt mi was there", daysAgo = 2)
        entry("Zed brought her mom", daysAgo = 3)
        assertEquals(
            mapOf("Mira Calder" to listOf("[Mom] called about the garden", "dinner at my [mom]'s, then home", "[aunt mi] was there")),
            listed(),
        )
        val linked = ok(link(mira, big, small, two))
        assertEquals(listOf("@Mom called about the garden", "dinner at my @mom's, then home", "@aunt_mi was there"), listOf(text(big), text(small), text(two)))
        val shown = f.journal.handleNames().first()
        assertEquals("Mom called about the garden", renderTokens(text(big), shown).text)
        assertEquals("dinner at my mom's, then home", renderTokens(text(small), shown).text)
        assertEquals("aunt mi was there", renderTokens(text(two), shown).text)
        assertEquals(3, f.people.page(mira).first()!!.mentionedIn.size)
        assertEquals(0, f.people.page(mira).first()!!.withHistory.size)
        assertEquals(3, ok(names.undo(linked)))
        assertEquals("dinner at my mom's, then home", text(small))
    }

    @Test fun aNicknameAfterTheirNameCountsToo() = runTest {
        ok(f.people.addNickname(mira, "Mom"))
        val both = entry("Saw Mira. Mom called.")
        entry("Mira again")
        assertEquals(listOf(both), names.namedAs(mira, "mom").first().map { it.entryId })
    }
}
