package com.lattice.features.settings.names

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
import com.lattice.core.data.util.DataResult
import com.lattice.core.ui.text.UiText
import com.lattice.core.ui.text.uiPlural
import com.lattice.core.ui.text.uiText
import com.lattice.features.settings.resources.Res
import com.lattice.features.settings.resources.old_names_failed
import com.lattice.features.settings.resources.old_names_hidden
import com.lattice.features.settings.resources.old_names_linked
import com.lattice.features.settings.resources.old_names_nothing_linked
import com.lattice.features.settings.resources.old_names_undo_changed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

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
    fun link()
    fun turnDown()
    fun undo(noticeId: Int)
    fun noticeShown(noticeId: Int)
}

/** The entries that may name one person (#48): tick them, then link them together or say it is somebody else. */
class PersonOldNamesViewModel(
    private val personId: Long,
    private val names: OldNamesRepository,
    people: PeopleRepository,
    private val settings: OldNamesSettings,
    private val clock: AppClock,
) : ViewModel(), PersonOldNamesActions {
    private sealed interface Done {
        data class Linked(val names: LinkedNames) : Done
        data class TurnedDown(val names: List<NotThem>) : Done
    }

    private data class Local(
        val ticked: Set<Long> = emptySet(),
        val working: Boolean = false,
        val notice: OldNamesNotice? = null,
        val done: Done? = null,
        val notices: Int = 0,
    ) {
        fun say(text: UiText, done: Done? = null) =
            copy(working = false, notice = OldNamesNotice(notices + 1, text, canUndo = done != null), done = done, notices = notices + 1)
    }

    private val local = MutableStateFlow(Local())

    val state: StateFlow<PersonOldNamesUiState> = combine(people.people(), openNames(names, settings), local) { everyone, open, local ->
        val entries = open.firstOrNull { it.person.id == personId }?.entries.orEmpty()
        PersonOldNamesUiState(
            today = clock.today(),
            person = everyone.firstOrNull { it.id == personId },
            entries = entries,
            ticked = local.ticked intersect entries.mapTo(HashSet()) { it.entryId },
            working = local.working,
            notice = local.notice,
        )
    }
        .catch { e ->
            if (e is CancellationException) throw e
            emit(PersonOldNamesUiState(clock.today(), failed = true))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MS), PersonOldNamesUiState(clock.today()))

    override fun tick(entryId: Long, on: Boolean) = local.update {
        if (it.working) it else it.copy(ticked = if (on) it.ticked + entryId else it.ticked - entryId)
    }

    override fun link() = withTicked { ticked ->
        when (val result = names.link(personId, ticked.map { it.entryId })) {
            is DataResult.Success -> {
                val count = result.data.texts.size
                local.update {
                    if (count == 0) {
                        it.copy(ticked = emptySet()).say(uiText(Res.string.old_names_nothing_linked))
                    } else {
                        it.copy(ticked = emptySet()).say(uiPlural(Res.plurals.old_names_linked, count, count), Done.Linked(result.data))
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
            it.copy(ticked = emptySet()).say(uiPlural(Res.plurals.old_names_hidden, turnedDown.size, turnedDown.size), Done.TurnedDown(turnedDown))
        }
    }

    /** Runs [action] with the ticked entries, one action at a time. */
    private fun withTicked(action: suspend (List<NameInEntry>) -> Unit) {
        val shown = state.value
        val ticked = shown.entries.orEmpty().filter { it.entryId in shown.ticked }
        if (ticked.isEmpty()) return
        run { action(ticked) }
    }

    override fun undo(noticeId: Int) {
        val done = local.value.takeIf { it.notice?.id == noticeId }?.done ?: return
        run {
            val all = when (done) {
                is Done.Linked -> when (val result = names.undo(done.names)) {
                    is DataResult.Success -> result.data == done.names.texts.size
                    else -> return@run fail()
                }

                is Done.TurnedDown -> {
                    settings.takeBack(done.names)
                    true
                }
            }
            local.update { if (all) it.copy(working = false, notice = null, done = null) else it.say(uiText(Res.string.old_names_undo_changed)) }
        }
    }

    private fun run(action: suspend () -> Unit) {
        if (local.value.working) return
        local.update { it.copy(working = true) }
        viewModelScope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail()
            }
        }
    }

    private fun fail() = local.update { it.say(uiText(Res.string.old_names_failed)) }

    override fun noticeShown(noticeId: Int) = local.update { if (it.notice?.id == noticeId && !it.working) it.copy(notice = null, done = null) else it }
}
