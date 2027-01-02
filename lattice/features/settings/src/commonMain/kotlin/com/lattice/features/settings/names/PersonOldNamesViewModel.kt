package com.lattice.features.settings.names

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lattice.core.data.model.PersonSummary
import com.lattice.core.data.repository.LinkedNames
import com.lattice.core.data.repository.NameInEntry
import com.lattice.core.data.repository.OldNamesRepository
import com.lattice.core.data.repository.PeopleRepository
import com.lattice.core.data.settings.NotThem
import com.lattice.core.data.settings.OldNamesSettings
import com.lattice.core.data.time.AppClock
import com.lattice.features.settings.resources.Res
import com.lattice.features.settings.resources.old_names_failed
import com.lattice.features.settings.resources.old_names_hidden
import com.lattice.features.settings.resources.old_names_linked
import com.lattice.features.settings.resources.old_names_nothing_linked
import com.lattice.features.settings.resources.old_names_undo_changed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import shared.base.result.DataResult
import shared.ui.text.UiText
import shared.ui.text.uiPlural
import shared.ui.text.uiText

/**
 * [person] and [entries] are null until read ([failed]: they couldn't be). [ticked] holds entry ids, all of them in
 * [entries]. While [working], nothing can be ticked or sent.
 */
data class PersonOldNamesUiState(
    val today: LocalDate,
    val person: PersonSummary? = null,
    val entries: List<NameInEntry>? = null,
    val ticked: Set<Long> = emptySet(),
    val working: Boolean = false,
    val failed: Boolean = false,
    val notice: OldNamesNotice? = null,
)

/** A line to show once, with Undo when [canUndo]. */
data class OldNamesNotice(val id: Int, val text: UiText, val canUndo: Boolean)

interface PersonOldNamesActions {
    fun tick(entryId: Long, on: Boolean)
    fun tickAll(on: Boolean)
    fun link()
    fun turnDown()
    fun undo(noticeId: Int)
    fun noticeShown(noticeId: Int)
}

/**
 * The entries that may name one person (#48): tick them, then link them together or say it is somebody else. They start
 * ticked where the name is [ticked], which the owner just said is this person (#419).
 */
class PersonOldNamesViewModel(
    private val personId: Long,
    private val names: OldNamesRepository,
    people: PeopleRepository,
    private val settings: OldNamesSettings,
    private val clock: AppClock,
    private val ticked: String? = null,
    private val saved: SavedStateHandle = SavedStateHandle(),
) : ViewModel(), PersonOldNamesActions {
    private sealed interface Done {
        val entries: Set<NameInEntry>

        data class Linked(override val entries: Set<NameInEntry>, val names: LinkedNames) : Done
        data class TurnedDown(override val entries: Set<NameInEntry>, val names: List<NotThem>) : Done
    }

    /** [handled] entries are off the page at once: reading a long journal again takes a moment, and a second tap would undo the Undo. */
    private data class Local(
        /** Null until the first tap: what the page starts with. */
        val ticked: Set<Long>? = null,
        val handled: Set<NameInEntry> = emptySet(),
        val working: Boolean = false,
        val notice: OldNamesNotice? = null,
        val done: Done? = null,
        val notices: Int = 0,
    ) {
        fun say(text: UiText, done: Done? = null) =
            copy(
                working = false,
                notice = OldNamesNotice(notices + 1, text, canUndo = done != null),
                done = done,
                notices = notices + 1,
            )

        fun finished(text: UiText, done: Done) = copy(ticked = emptySet(), handled = handled + done.entries).say(text, done)
    }

    private val local = MutableStateFlow(Local(ticked = saved.get<LongArray>(TICKED)?.toSet()))

    init {
        // What was unticked must not be ticked again when Android has stopped the app in between.
        viewModelScope.launch { local.map { it.ticked }.distinctUntilChanged().collect { if (it != null) saved[TICKED] = it.toLongArray() } }
    }

    val state: StateFlow<PersonOldNamesUiState> = combine(people.people().distinctUntilChanged(), openNames(names, settings), startTicked(), local) {
            everyone,
            open,
            start,
            local,
        ->
        val entries = open.firstOrNull { it.person.id == personId }?.entries.orEmpty().filter { it !in local.handled }
        PersonOldNamesUiState(
            today = clock.today(),
            person = everyone.firstOrNull { it.id == personId },
            entries = entries,
            ticked = (local.ticked ?: start) intersect entries.mapTo(HashSet()) { it.entryId },
            working = local.working,
            notice = local.notice,
        )
    }
        .catch { e ->
            if (e is CancellationException) throw e
            emit(PersonOldNamesUiState(clock.today(), failed = true))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MS), PersonOldNamesUiState(clock.today()))

    /** The entries that say [ticked], also where another name of theirs comes first and is the one shown. */
    private fun startTicked(): Flow<Set<Long>> =
        if (ticked == null) flowOf(emptySet()) else names.namedAs(personId, ticked).map { found -> found.mapTo(HashSet()) { it.entryId } }

    override fun tick(entryId: Long, on: Boolean) = local.update {
        val now = it.ticked ?: state.value.ticked
        if (it.working) it else it.copy(ticked = if (on) now + entryId else now - entryId)
    }

    override fun tickAll(on: Boolean) = local.update {
        if (it.working) it else it.copy(ticked = if (on) state.value.entries.orEmpty().mapTo(HashSet()) { e -> e.entryId } else emptySet())
    }

    override fun link() = withTicked { ticked ->
        when (val result = names.link(personId, ticked)) {
            is DataResult.Success -> {
                val linked = result.data.texts.mapTo(HashSet()) { it.entryId }
                val count = linked.size
                local.update {
                    if (count == 0) {
                        it.copy(ticked = emptySet()).say(uiText(Res.string.old_names_nothing_linked))
                    } else {
                        it.finished(
                            uiPlural(Res.plurals.old_names_linked, count, count),
                            Done.Linked(
                                ticked.filterTo(HashSet()) { e ->
                                    e.entryId in linked
                                },
                                result.data,
                            ),
                        )
                    }
                }
            }

            else -> fail()
        }
    }

    override fun turnDown() = withTicked { ticked ->
        val turnedDown = ticked.map { it.notThem(personId) }
        settings.turnDown(turnedDown)
        local.update {
            it.finished(uiPlural(Res.plurals.old_names_hidden, turnedDown.size, turnedDown.size), Done.TurnedDown(ticked.toSet(), turnedDown))
        }
    }

    /** Runs [action] with the ticked entries, one action at a time. */
    private fun withTicked(action: suspend (List<NameInEntry>) -> Unit) {
        // The ticks of this moment: the page's state may be one tap behind.
        val now = local.value
        val entries = state.value.entries.orEmpty()
        val on = now.ticked ?: state.value.ticked
        val ticked = entries.filter { it.entryId in on && it !in now.handled }
        if (ticked.isEmpty()) return
        run { action(ticked) }
    }

    override fun undo(noticeId: Int) {
        val done = local.value.takeIf { it.notice?.id == noticeId }?.done ?: return
        run(done) {
            val all = when (done) {
                is Done.Linked -> when (val result = names.undo(done.names)) {
                    is DataResult.Success -> result.data == done.names.texts.size
                    else -> return@run fail(done)
                }

                is Done.TurnedDown -> {
                    settings.takeBack(done.names)
                    true
                }
            }
            local.update {
                val back = it.copy(handled = it.handled - done.entries)
                if (all) back.copy(working = false) else back.say(uiText(Res.string.old_names_undo_changed))
            }
        }
    }

    /** One at a time. The last notice goes as this starts, so its Undo can't be tapped in vain. [undoing] can be tried again if it fails. */
    private fun run(undoing: Done? = null, action: suspend () -> Unit) {
        if (local.value.working) return
        local.update { it.copy(working = true, notice = null, done = null) }
        viewModelScope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(undoing)
            }
        }
    }

    private fun fail(undoing: Done? = null) = local.update { it.say(uiText(Res.string.old_names_failed), undoing) }

    override fun noticeShown(noticeId: Int) = local.update { if (it.notice?.id == noticeId) it.copy(notice = null, done = null) else it }
}

/** Not "ticked": the route's own argument has that name, and its values are in the same [SavedStateHandle]. */
private const val TICKED = "ticked_entries"
