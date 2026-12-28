package com.closet.core.data.repository

import co.touchlab.kermit.Logger
import com.closet.core.data.time.AppClock
import com.closet.core.data.time.days
import com.closet.core.data.util.DataResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/** What "Wear today" did. */
sealed interface WearResult {
    /** In today's journal; [logId] is null when it already was, so there is nothing to undo. */
    data class Worn(val itemIds: Set<Long>, val logId: Long?) : WearResult

    data object Failed : WearResult
}

/** The outfits put in the journal from one screen with "Wear today"; the suggestions and the assistant each have one. */
class SuggestionWears(
    private val wearer: SuggestionWearer,
    private val clock: AppClock,
    private val scope: CoroutineScope,
) {
    private val _worn = MutableStateFlow<Map<Set<Long>, LocalDate>>(emptyMap())

    /** The outfits, by their pieces, and the day each was worn: yesterday's can be worn again. */
    val worn: StateFlow<Map<Set<Long>, LocalDate>> = _worn.asStateFlow()

    // A channel keeps what happened while the screen was away, and says it once.
    private val _results = Channel<WearResult>(Channel.UNLIMITED)
    val results: Flow<WearResult> = _results.receiveAsFlow()

    val days: Flow<LocalDate> = clock.days()

    fun today(): LocalDate = clock.today()

    /** Puts the outfit in today's journal, and only there. A second tap does nothing, nor does one on an outfit [forDay] another day. */
    fun wear(itemIds: Set<Long>, forDay: LocalDate? = null) {
        val today = clock.today()
        if (itemIds.isEmpty() || (forDay != null && forDay != today) || _worn.value[itemIds] == today) return
        _worn.update { it + (itemIds to today) }
        scope.launch {
            when (val result = wearer.wear(itemIds.toList())) {
                is DataResult.Success -> _results.send(WearResult.Worn(itemIds, result.data.id.takeIf { result.data.isNew }))
                else -> {
                    _worn.update { it - setOf(itemIds) }
                    _results.send(WearResult.Failed)
                }
            }
        }
    }

    fun undo(worn: WearResult.Worn) {
        val logId = worn.logId ?: return
        scope.launch {
            try {
                wearer.undo(logId)
                _worn.update { it - setOf(worn.itemIds) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                log.w(e) { "undoing a wear failed" }
                _results.send(WearResult.Failed)
            }
        }
    }

    private companion object {
        val log = Logger.withTag("SuggestionWears")
    }
}
