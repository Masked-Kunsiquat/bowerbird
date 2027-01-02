package com.lattice.core.data.repository

import com.lattice.core.data.model.EntryDraft
import com.lattice.core.data.tokens.renderTokens
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import shared.base.result.DataResult

/** Names nobody was added for (#419), over invented entries. */
class NewNamesRepositoryTest {
    private val f = RepoFixture()
    private val names = NewNamesRepository(f.db, f.journal, f.people, f.clock)
    private val old = OldNamesRepository(f.db, f.journal, f.people, f.clock)

    @AfterTest fun tearDown() = f.db.close()

    private fun <T> ok(r: DataResult<T>): T = assertIs<DataResult.Success<T>>(r).data

    private suspend fun write(vararg texts: String) = texts.map { ok(f.journal.saveEntry(null, EntryDraft(it, null))) }

    private suspend fun offered(least: Int = 2) = names.unknown(least).first().map { it.name to it.entries.size }

    @Test fun aNameIsOfferedWithItsSentencesUntilSomebodyIsAdded() = runTest {
        ok(f.people.create("Mira Calder", "mira"))
        write("Long day. Told Tomas and @mira about it. Bed.", "Tomas called", "Mira called", "Mira called again", "Elsie called")
        assertEquals(listOf("Tomas" to 2), offered())
        val first = names.unknown(2).first().single().entries.single { it.text.startsWith("Long") }
        assertEquals("Told Tomas and Mira Calder about it.", first.sentence)
        assertEquals("Tomas", first.sentence.substring(first.name))

        val id = ok(f.people.createFound("Tomas"))
        assertEquals(emptyList(), offered())
        assertEquals(2, old.named().first().single { it.person.id == id }.entries.size)
    }

    @Test fun anIgnoredNameStaysAwayUntilItIsBroughtBack() = runTest {
        write("Told Biscuit to sit", "Biscuit came back", "Told Zelda", "Zelda called")
        ok(names.ignore("Biscuit"))
        ok(names.ignore("Biscuit"))
        ok(names.ignore("Zelda"))
        assertEquals(emptyList(), offered())
        assertEquals(setOf("Biscuit", "Zelda"), names.ignored().first().toSet())
        write("Biscuit called")
        assertEquals(emptyList(), offered())
        ok(names.bringBack("Biscuit"))
        assertEquals(listOf("Biscuit" to 3), offered())
        assertEquals(listOf("Zelda"), names.ignored().first())
    }

    @Test fun anotherNameForSomebodyIsNotOfferedEither() = runTest {
        val nadia = ok(f.people.create("Nadia Berg", "nadia"))
        write("Aunt Nadi called", "met Aunt Nadi")
        assertEquals(listOf("Aunt Nadi" to 2), offered())
        ok(f.people.addNickname(nadia, "Aunt Nadi"))
        assertEquals(emptyList(), offered())
    }

    @Test fun someoneAddedAsMomIsFoundWithoutTheCapitalAndKeepsItAfterARename() = runTest {
        write("my mom called", "Mom again")
        assertEquals(listOf("Mom" to 2), offered())
        val mom = ok(f.people.createFound("Mom"))
        val found = old.named().first().single()
        assertEquals(2, found.entries.size)
        ok(old.link(mom, found.entries))
        val shown = f.journal.timeline().first().map { renderTokens(it.text, f.journal.handleNames().first()).text }.toSet()
        assertEquals(setOf("my mom called", "Mom again"), shown)
        assertEquals(emptyList(), f.people.page(mom).first()!!.nicknames)
        ok(f.people.rename(mom, "Nadia Berg", "nadia"))
        assertEquals(listOf("Mom"), f.people.page(mom).first()!!.nicknames.map { it.name })
    }

    @Test fun aTakenHandleGetsANumber() = runTest {
        ok(f.people.create("Carol Ames", "aunt_carol"))
        val id = ok(f.people.createFound("Aunt Carol"))
        assertEquals("aunt_carol2", f.people.people().first().single { it.id == id }.handle)
        assertIs<DataResult.Error>(f.people.createFound("!!"))
    }
}
