package com.lattice.features.settings.names

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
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

/** A name nobody was added for (#419), over the real repositories, with invented entries. */
@OptIn(ExperimentalTestApi::class)
class NewNameTest {
    private val clock = FixedAppClock(Instant.parse("2026-12-04T12:00:00Z"))
    private lateinit var db: LatticeDatabase
    private lateinit var people: PeopleRepository
    private lateinit var newNames: NewNamesRepository
    private lateinit var oldNames: OldNamesRepository
    private val vms = TestViewModels()
    private val scope = CoroutineScope(SupervisorJob())

    @BeforeTest fun setUp() {
        db = inMemoryLatticeDatabase()
        val journal = JournalRepository(db, clock, InMemoryPhotoStore())
        people = PeopleRepository(db, journal, clock)
        newNames = NewNamesRepository(db, journal, people, clock)
        oldNames = OldNamesRepository(db, journal, people, clock)
        for (text in listOf("Told Tomas about it", "Tomas called", "I miss Tomas")) done { journal.saveEntry(null, EntryDraft(text, null)) }
    }

    @AfterTest fun tearDown() {
        vms.clear(scope)
        db.close()
    }

    private fun <T> done(call: suspend () -> DataResult<T>): T = (runBlocking { call() } as DataResult.Success).data

    private fun everyone() = runBlocking { people.people().first() }

    private fun ComposeUiTest.open(): NewNameViewModel {
        val vm = vms.track(NewNameViewModel("Tomas", newNames, people, clock))
        setContent {
            val state by vm.state.collectAsState()
            LatticeTheme { NewNameContent(state, vm, onBack = {}) }
        }
        shows("Tomas called")
        return vm
    }

    private fun ComposeUiTest.shows(text: String) = waitUntil(timeoutMillis = WAIT_MS) { runCatching { onNodeWithText(text).assertExists() }.isSuccess }

    private fun ComposeUiTest.endsWith(vm: NewNameViewModel): NewNameDone {
        waitUntil(timeoutMillis = WAIT_MS) { vm.state.value.done != null }
        return vm.state.value.done!!
    }

    @Test fun addingMakesOnePersonHoweverOftenItIsTapped() = runComposeUiTest {
        val vm = open()
        shows("In 3 entries. Is this someone you know?")
        runOnUiThread {
            vm.add()
            vm.add()
        }
        val done = endsWith(vm)
        val person = everyone().single()
        assertEquals(NewNameDone.Person(person.id), done)
        assertEquals("Tomas" to "tomas", person.displayName to person.handle)
        runOnUiThread { vm.add() }
        waitForIdle()
        // Starting again would have cleared it.
        assertEquals(done, vm.state.value.done)
        // A second one would be @tomas2, and would be in before this third one.
        done { people.create("Zed", "zed") }
        assertEquals(setOf("tomas", "zed"), everyone().map { it.handle }.toSet())
    }

    @Test fun thePageGoesOnOnceItIsSaved() = runComposeUiTest {
        var person: Long? = null
        val vm = vms.track(NewNameViewModel("Tomas", newNames, people, clock))
        setContent { LatticeTheme { NewNameScreen("Tomas", onPerson = { person = it }, onBack = {}, viewModel = vm) } }
        shows("Tomas called")
        onNodeWithTag("new-name-add").performClick()
        waitUntil(timeoutMillis = WAIT_MS) { person != null }
        assertEquals(everyone().single().id, person)
    }

    @Test fun itCanBeAnotherNameForSomebody() = runComposeUiTest {
        val sam = done { people.create("Sam Lee", "sam") }
        done { people.create("Mira Calder", "mira") }
        val vm = open()
        onNodeWithTag("new-name-nickname").performClick()
        onNodeWithTag("who-find").performTextInput("lee")
        onNodeWithText("Mira Calder").assertDoesNotExist()
        onNodeWithTag("who-$sam").performClick()
        assertEquals(NewNameDone.Person(sam), endsWith(vm))
        assertEquals(listOf("Tomas"), everyone().single { it.id == sam }.nicknames.map { it.name })
    }

    @Test fun notAPersonIsIgnoredUntilBroughtBack() = runComposeUiTest {
        val vm = open()
        onNodeWithTag("new-name-ignore").performClick()
        assertEquals(NewNameDone.Ignored, endsWith(vm))
        val list = vms.track(OldNamesViewModel(oldNames, newNames, InMemoryOldNamesSettings()))
        val state = runBlocking { list.state.first { it.people != null } }
        assertEquals(emptyList<String>() to 1, state.unknown.map { it.name } to state.ignored)
        assertEquals(emptyList(), everyone())
    }

    @Test fun anIgnoredNameComesBack() = runComposeUiTest {
        done { newNames.ignore("Tomas") }
        val vm = vms.track(IgnoredNamesViewModel(newNames))
        setContent { LatticeTheme { IgnoredNamesScreen(onBack = {}, viewModel = vm) } }
        shows("Tomas")
        onNodeWithText("Bring back").performClick()
        shows("No ignored names.")
        assertEquals(listOf("Tomas"), runBlocking { newNames.unknown().first() }.map { it.name })
    }

    @Test fun theListHasWhoIsAddedAndWhoIsNot() = runComposeUiTest {
        done { people.create("Mira Calder", "mira") }
        val journal = JournalRepository(db, clock, InMemoryPhotoStore())
        done { journal.saveEntry(null, EntryDraft("Tea with Mira", null)) }
        val vm = vms.track(OldNamesViewModel(oldNames, newNames, InMemoryOldNamesSettings()))
        var opened = ""
        setContent {
            val state by vm.state.collectAsState()
            LatticeTheme { OldNamesContent(state, onPerson = {}, onName = { opened = it }, onIgnored = {}, onBack = {}) }
        }
        shows("Added, but not linked")
        shows("“Tea with Mira”")
        shows("Not added yet")
        onNodeWithTag("new-name-Tomas").performClick()
        assertEquals("Tomas", opened)
    }

    private companion object {
        const val WAIT_MS = 10_000L
    }
}
