package com.lattice.features.settings.names

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.lifecycle.SavedStateHandle
import com.lattice.core.data.db.LatticeDatabase
import com.lattice.core.data.db.testing.inMemoryLatticeDatabase
import com.lattice.core.data.model.EntryDraft
import com.lattice.core.data.repository.JournalRepository
import com.lattice.core.data.repository.NewNamesRepository
import com.lattice.core.data.repository.OldNamesRepository
import com.lattice.core.data.repository.PeopleRepository
import com.lattice.core.data.testing.InMemoryOldNamesSettings
import com.lattice.core.data.testing.InMemoryPhotoStore
import com.lattice.core.data.time.FixedAppClock
import com.lattice.core.ui.testing.TestViewModels
import com.lattice.core.ui.theme.LatticeTheme
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import shared.base.result.DataResult

/** The two pages over the real repositories (#48), with invented entries. */
@OptIn(ExperimentalTestApi::class)
class PersonOldNamesTest {
    private val clock = FixedAppClock(Instant.parse("2026-12-04T12:00:00Z"))
    private lateinit var db: LatticeDatabase
    private lateinit var journal: JournalRepository
    private lateinit var people: PeopleRepository
    private lateinit var names: OldNamesRepository
    private val settings = InMemoryOldNamesSettings()
    private val vms = TestViewModels()
    private val scope = CoroutineScope(SupervisorJob())
    private var mira = 0L
    private var tea = 0L
    private var call = 0L

    @BeforeTest fun setUp() {
        db = inMemoryLatticeDatabase()
        journal = JournalRepository(db, clock, InMemoryPhotoStore())
        people = PeopleRepository(db, journal, clock)
        names = OldNamesRepository(db, journal, people, clock)
        mira = done { people.create("Mira Calder", "mira") }
        tea = done { journal.saveEntry(null, EntryDraft("Tea with Mira", null)) }
        call = done { journal.saveEntry(null, EntryDraft("Mira called", null)) }
    }

    @AfterTest fun tearDown() {
        vms.clear(scope)
        db.close()
    }

    private fun <T> done(call: suspend () -> DataResult<T>): T = (runBlocking { call() } as DataResult.Success).data

    private fun text(id: Long) = runBlocking { journal.item(id).first()!!.text }

    private fun ComposeUiTest.open(ticked: String? = null, saved: SavedStateHandle = SavedStateHandle()): PersonOldNamesViewModel {
        val vm = vms.track(PersonOldNamesViewModel(mira, names, people, settings, clock, ticked, saved))
        setContent {
            val state by vm.state.collectAsState()
            LatticeTheme { PersonOldNamesContent(state, vm, onBack = {}) }
        }
        shows("Tea with Mira")
        return vm
    }

    private fun ComposeUiTest.shows(text: String) = waitUntil(timeoutMillis = WAIT_MS) { runCatching { onNodeWithText(text).assertExists() }.isSuccess }

    private fun ComposeUiTest.gone(text: String) = waitUntil(timeoutMillis = WAIT_MS) { runCatching { onNodeWithText(text).assertDoesNotExist() }.isSuccess }

    private fun ComposeUiTest.tick(id: Long) {
        onNodeWithTag("old-name-$id").performClick()
        waitForIdle()
    }

    @Test fun nothingIsTickedAndNothingCanBeSentUntilItIs() = runComposeUiTest {
        open()
        onNodeWithTag("old-name-$tea").assertIsOff()
        onNodeWithTag("old-names-link").assertIsNotEnabled()
        onNodeWithTag("old-names-not-them").assertIsNotEnabled()
    }

    @Test fun onlyTheTickedEntriesAreLinkedAndUndoPutsThemBack() = runComposeUiTest {
        open()
        tick(tea)
        shows("Link 1 entry")
        onNodeWithTag("old-names-link").performClick()
        shows("Linked 1 entry")
        gone("Tea with Mira")
        assertEquals(listOf("Tea with @mira", "Mira called"), listOf(text(tea), text(call)))
        onNodeWithText("Undo").performClick()
        shows("Tea with Mira")
        assertEquals("Tea with Mira", text(tea))
    }

    @Test fun turnedDownOnesStayAwayWithTheirTextAsItWasUntilUndo() = runComposeUiTest {
        open()
        tick(call)
        onNodeWithText("Not Mira Calder").performClick()
        shows("1 entry won't be asked about again")
        gone("Mira called")
        assertEquals("Mira called", text(call))
        assertEquals(listOf(listOf(tea)), runBlocking { openNames(names, settings).first() }.map { p -> p.entries.map { it.entryId } })
        onNodeWithText("Undo").performClick()
        shows("Mira called")
    }

    @Test fun whenTheChoiceCantBeSavedItSaysSoAndKeepsTheTick() = runComposeUiTest {
        open()
        settings.failSaves = true
        tick(call)
        onNodeWithTag("old-names-not-them").performClick()
        shows("That didn't work. Nothing was changed.")
        shows("Link 1 entry")
        shows("Mira called")
    }

    /** Straight at the view model, with no time for the page to catch up in between. */
    @Test fun anEntryUntickedJustBeforeLinkIsLeftOut() = runComposeUiTest {
        val vm = open()
        tick(tea)
        tick(call)
        shows("Link 2 entries")
        runOnUiThread {
            vm.tick(tea, false)
            vm.link()
        }
        shows("Linked 1 entry")
        assertEquals(listOf("Tea with Mira", "@mira called"), listOf(text(tea), text(call)))
    }

    /** Edited behind the page: only the other one is linked, and this one comes back as it reads now. */
    @Test fun anEntryThatWasSkippedStaysOnThePage() = runComposeUiTest {
        val vm = open()
        tick(tea)
        tick(call)
        shows("Link 2 entries")
        // On the page's own thread, so it can't show the edit before the tap.
        runOnUiThread {
            assertEquals(tea, done { journal.saveEntry(tea, EntryDraft("Cake with Mira", null)) })
            vm.link()
        }
        shows("Linked 1 entry")
        shows("Cake with Mira")
        assertEquals("@mira called", text(call))
    }

    @Test fun anUndoThatFailsCanBeTriedAgain() = runComposeUiTest {
        open()
        tick(call)
        onNodeWithTag("old-names-not-them").performClick()
        shows("Undo")
        settings.failSaves = true
        onNodeWithText("Undo").performClick()
        shows("That didn't work. Nothing was changed.")
        settings.failSaves = false
        onNodeWithText("Undo").performClick()
        shows("Mira called")
    }

    @Test fun afterTheLastOneItSaysThereAreNoneLeft() = runComposeUiTest {
        open()
        tick(tea)
        tick(call)
        onNodeWithText("Link 2 entries").performClick()
        shows("No entries left to check for Mira Calder.")
    }

    @Test fun theListCountsEachPersonsEntriesAndOpensThem() = runComposeUiTest {
        val vm = vms.track(OldNamesViewModel(names, NewNamesRepository(db, journal, people, clock), settings))
        val opened = mutableListOf<Long>()
        setContent {
            val state by vm.state.collectAsState()
            LatticeTheme { OldNamesContent(state, onPerson = { opened += it }, onName = {}, onIgnored = {}, onBack = {}) }
        }
        shows("“Mira called”")
        // The whole row is one thing to hear: who, what and how many.
        onNodeWithTag("old-names-$mira").assertTextEquals("Mira Calder", "“Mira called”", "2 entries")
        onNodeWithTag("old-names-$mira").performClick()
        assertEquals(listOf(mira), opened)
    }

    @Test fun allAreTickedAndUntickedTogether() = runComposeUiTest {
        open()
        onNodeWithText("Select all").performClick()
        shows("Link 2 entries")
        tick(tea)
        shows("Link 1 entry")
        onNodeWithText("Select all").performClick()
        onNodeWithText("Deselect all").performClick()
        shows("Select all")
        onNodeWithTag("old-names-link").assertIsNotEnabled()
    }

    /** As after "Add Mira" (#419). */
    @Test fun aNameJustGivenStartsTicked() = runComposeUiTest {
        open(ticked = "Mira")
        shows("Link 2 entries")
        tick(tea)
        shows("Link 1 entry")
        onNodeWithTag("old-names-link").performClick()
        shows("Linked 1 entry")
        assertEquals(listOf("Tea with Mira", "@mira called"), listOf(text(tea), text(call)))
        // What was left out stays left out.
        shows("Tea with Mira")
        onNodeWithTag("old-names-link").assertIsNotEnabled()
    }

    @Test fun aNameThatComesSecondInAnEntryIsTickedToo() = runComposeUiTest {
        done { people.addNickname(mira, "Mimi") }
        val both = done { journal.saveEntry(null, EntryDraft("Saw Mira. Mimi called.", null)) }
        open(ticked = "Mimi")
        shows("Link 1 entry")
        onNodeWithTag("old-name-$both").assertIsOn()
    }

    /** Android may stop the app and open the page again. */
    @Test fun whatWasUntickedStaysSo() = runComposeUiTest {
        // As Navigation fills it: with the route's own arguments.
        val saved = SavedStateHandle(mapOf("personId" to mira, "ticked" to "Mira"))
        val first = vms.track(PersonOldNamesViewModel(mira, names, people, settings, clock, "Mira", saved))
        runBlocking { first.state.first { it.ticked.size == 2 } }
        runOnUiThread { first.tick(tea, false) }
        waitUntil(timeoutMillis = WAIT_MS) { saved.get<LongArray>("ticked_entries") != null }
        open(ticked = "Mira", saved = saved)
        onNodeWithTag("old-name-$tea").assertIsOff()
        shows("Link 1 entry")
    }

    private companion object {
        const val WAIT_MS = 10_000L
    }
}
