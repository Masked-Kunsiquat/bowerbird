package com.lattice.features.settings.names

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lattice.core.data.repository.NameInEntry
import com.lattice.core.data.repository.NamedPerson
import com.lattice.core.data.repository.OldNamesRepository
import com.lattice.core.data.settings.NotThem
import com.lattice.core.data.settings.OldNamesSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** [people] is null until the journal is read; [failed]: it couldn't be. */
data class OldNamesUiState(val people: List<NamedPerson>? = null, val failed: Boolean = false)

/** "Find people in old entries" (#48): everyone an entry names without a link, and in how many. */
class OldNamesViewModel(names: OldNamesRepository, settings: OldNamesSettings) : ViewModel() {
    val state: StateFlow<OldNamesUiState> = openNames(names, settings)
        .map { OldNamesUiState(it) }
        .catch { e ->
            if (e is CancellationException) throw e
            emit(OldNamesUiState(failed = true))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MS), OldNamesUiState())
}

/** What [names] finds, without what the owner turned down. */
internal fun openNames(names: OldNamesRepository, settings: OldNamesSettings): Flow<List<NamedPerson>> =
    combine(names.named(), settings.turnedDown) { people, turnedDown ->
        if (turnedDown.isEmpty()) return@combine people
        people.mapNotNull { named ->
            val open = named.entries.filter { it.notThem(named.person.id) !in turnedDown }
            if (open.isEmpty()) null else named.copy(entries = open)
        }.sortedByDescending { it.entries.size }
    }.flowOn(Dispatchers.Default)

internal fun NameInEntry.notThem(personId: Long) = NotThem(entryId, createdAt, personId)

/** Long enough for a rotation; a page behind another doesn't read the whole journal again at each link. */
internal const val STOP_AFTER_MS = 5_000L
