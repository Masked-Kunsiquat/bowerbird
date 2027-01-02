package com.lattice.features.settings.names

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lattice.core.data.model.PersonSummary
import com.lattice.core.data.repository.NameInEntry
import com.lattice.core.data.repository.NewNamesRepository
import com.lattice.core.data.repository.PeopleRepository
import com.lattice.core.data.time.AppClock
import com.lattice.core.data.util.AppError
import com.lattice.core.ui.text.refusalText
import com.lattice.features.settings.resources.Res
import com.lattice.features.settings.resources.new_name_taken
import com.lattice.features.settings.resources.old_names_failed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import shared.base.result.DataResult
import shared.ui.text.UiText
import shared.ui.text.uiText

/**
 * [entries] is null until read ([failed]: they couldn't be). [people] are the ones it may be another name for. [done]:
 * what the page came to, and it closes.
 */
data class NewNameUiState(
    val name: String,
    val today: LocalDate,
    val entries: List<NameInEntry>? = null,
    val people: List<PersonSummary> = emptyList(),
    val working: Boolean = false,
    val failed: Boolean = false,
    val message: UiText? = null,
    val done: NewNameDone? = null,
)

sealed interface NewNameDone {
    /** It is [personId]: their entries can be linked now. */
    data class Person(val personId: Long) : NewNameDone
    data object Ignored : NewNameDone
}

interface NewNameActions {
    fun add()
    fun nicknameFor(personId: Long)
    fun ignore()
    fun messageShown()
}

/** A name nobody was added for (#419): add them, say it is another name for somebody, or that it is no person. */
class NewNameViewModel(
    private val name: String,
    private val names: NewNamesRepository,
    private val people: PeopleRepository,
    clock: AppClock,
) : ViewModel(), NewNameActions {
    private data class Local(val working: Boolean = false, val message: UiText? = null, val done: NewNameDone? = null)

    private val local = MutableStateFlow(Local())

    val state: StateFlow<NewNameUiState> = combine(names.unknown(), people.people().distinctUntilChanged(), local) { unknown, everyone, local ->
        NewNameUiState(
            name = name,
            today = clock.today(),
            entries = unknown.firstOrNull { it.name == name }?.entries.orEmpty(),
            people = everyone.filterNot { it.archived }.sortedBy { it.displayName.lowercase() },
            working = local.working || local.done != null,
            message = local.message,
            done = local.done,
        )
    }
        .catch { e ->
            if (e is CancellationException) throw e
            emit(NewNameUiState(name, clock.today(), failed = true))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MS), NewNameUiState(name, clock.today()))

    override fun add() = finish {
        when (val added = people.createFound(name)) {
            is DataResult.Success -> DataResult.Success(NewNameDone.Person(added.data))
            is DataResult.Error -> added
        }
    }

    override fun nicknameFor(personId: Long) = finish {
        when (val added = people.addNickname(personId, name)) {
            is DataResult.Success -> DataResult.Success(NewNameDone.Person(personId))
            is DataResult.Error -> added
        }
    }

    override fun ignore() = finish {
        when (val ignored = names.ignore(name)) {
            is DataResult.Success -> DataResult.Success(NewNameDone.Ignored)
            is DataResult.Error -> ignored
        }
    }

    /** One at a time, and nothing after the first that worked: a second tap must not add a second person. */
    private fun finish(step: suspend () -> DataResult<NewNameDone>) {
        if (local.value.working || local.value.done != null) return
        local.value = Local(working = true)
        viewModelScope.launch {
            local.value = when (val result = step()) {
                is DataResult.Success -> Local(done = result.data)

                is DataResult.Error -> {
                    val taken = result.throwable is AppError.ValidationError.HandleTaken
                    Local(message = if (taken) uiText(Res.string.new_name_taken) else result.throwable.refusalText(uiText(Res.string.old_names_failed)))
                }
            }
        }
    }

    override fun messageShown() = local.update { it.copy(message = null) }
}
