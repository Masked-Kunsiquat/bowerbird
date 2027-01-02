package com.lattice.features.journal.entry.read

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.lattice.core.ai.DetailSuggester
import com.lattice.core.ai.GIFT_IDEA
import com.lattice.core.ai.GroundedSuggestion
import com.lattice.core.ai.splitSentences
import com.lattice.core.data.db.ContactMode
import com.lattice.core.data.model.DetailCategory
import com.lattice.core.data.model.PersonSummary
import com.lattice.core.data.model.TimelineItem
import com.lattice.core.data.model.WithPerson
import com.lattice.core.data.repository.JournalRepository
import com.lattice.core.data.repository.PeopleRepository
import com.lattice.core.data.repository.PersonMemoryRepository
import com.lattice.core.data.settings.SuggestionSettings
import com.lattice.core.data.time.AppClock
import com.lattice.core.data.util.InputProblem
import com.lattice.core.ui.text.refusalText
import com.lattice.core.ui.text.text
import com.lattice.features.journal.resources.Res
import com.lattice.features.journal.resources.message_could_not_save
import com.lattice.features.journal.resources.message_saved_to
import com.lattice.features.journal.resources.message_saved_to_person
import com.lattice.features.journal.resources.message_with_call
import com.lattice.features.journal.resources.message_with_in_person
import com.lattice.features.journal.resources.message_with_messages
import com.lattice.features.journal.text.text
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import shared.base.result.DataResult
import shared.nano.NanoInitializer
import shared.ui.text.UiText
import shared.ui.text.uiText

/**
 * Where "Save to…" puts the text: a detail category, or the person's gift ideas. A distinct value,
 * never a name: a user category may itself be called "Gift idea".
 */
sealed interface SaveTarget {
    val label: String

    data class Category(val id: Long, val name: String) : SaveTarget {
        override val label: String get() = name
    }

    data object GiftIdea : SaveTarget {
        override val label: String get() = GIFT_IDEA
    }
}

/**
 * What one save is for, so the same write cannot start twice while the first is still running: a
 * "Save to…" sheet's [sentence] for a person, or one card row for a person.
 */
sealed interface SaveRequest {
    data class Sentence(val personId: Long, val sentence: String) : SaveRequest
    data class Suggestion(val personId: Long, val suggestion: GroundedSuggestion) : SaveRequest
    data class Date(val personId: Long, val suggestion: DateSuggestion) : SaveRequest
}

/** Someone just marked "with" on the saved entry, and the [message] that offers to undo it. */
data class Marked(val message: UiText, val with: WithPerson)

data class EntryUiState(
    val loaded: Boolean = false,
    /** The entry is gone (deleted, or never existed); the screen leaves. */
    val notFound: Boolean = false,
    val entry: TimelineItem? = null,
    /** The entry text split exactly as Find details splits it, so indices match. */
    val sentences: List<String> = emptyList(),
    val zone: TimeZone = TimeZone.UTC,
    /** Lowercase handle to the person's name, for showing tokens as names (as the timeline does). */
    val names: Map<String, String> = emptyMap(),
    /** Person id to the mode written with that "with" contact (null when none); a mention is never a key. */
    val contactModes: Map<Long, ContactMode?> = emptyMap(),
    /** Today, for the title's day part ("Saturday evening" or a date). */
    val today: LocalDate = LocalDate(1970, 1, 1),
    /** "Save to…" choices: the entry's people ("with", then mentioned), then everyone else not archived. */
    val people: List<PersonSummary> = emptyList(),
    /** Visible detail categories, in their order. "Gift idea" is added by the sheet. */
    val categories: List<DetailCategory> = emptyList(),
    /** Run Find details once (route flag, or an edit was just saved), once the read view is resumed. Cleared once acted on. */
    val suggest: Boolean = false,
    /** Suggestions are on in Settings: "Find details" is shown. Null until the setting is read. */
    val suggestionsEnabled: Boolean? = null,
    val nano: NanoReadiness = NanoReadiness.UNKNOWN,
    val card: SuggestionCardState = SuggestionCardState.Hidden,
    /** Saves still writing; a second save for the same request is refused until its first ends. */
    val savesInFlight: Set<SaveRequest> = emptySet(),
    /** A one-shot snackbar message. */
    val message: UiText? = null,
    /** The last mark made here and the message that says so. */
    val marked: Marked? = null,
    /** That is still being written: another tap waits. */
    val marking: Boolean = false,
) {
    /** Who Undo takes back. Only while the mark's own message shows: another one has nothing to undo. */
    val undoWith: WithPerson? get() = marked?.takeIf { it.message === message }?.with

    /** "Find details" is shown only while suggestions are on. */
    val showFindDetails: Boolean get() = suggestionsEnabled == true

    /** …and it is enabled once Nano is ready, or known to be missing (then it finds dates only), for a loaded entry, while no search runs. */
    val canFindDetails: Boolean
        get() = showFindDetails && nano.isKnown && entry != null && card != SuggestionCardState.Loading

    /** The category names the model may pick from: the visible categories, then "Gift idea". */
    val suggestionCategories: List<String> get() = categories.map { it.name } + GIFT_IDEA

    /** What the visible built-in categories are called, by key. */
    val builtinCategories: Map<String, String>
        get() = categories.mapNotNull { category -> category.builtinKey?.let { it to category.name } }.toMap()

    /** The card's save choices: the visible categories, then the gift-idea target. */
    val saveTargets: List<SaveTarget>
        get() = categories.map { SaveTarget.Category(it.id, it.name) } + SaveTarget.GiftIdea
}

private val log = Logger.withTag("EntryRead")

class EntryViewModel(
    private val journal: JournalRepository,
    private val people: PeopleRepository,
    private val memory: PersonMemoryRepository,
    private val clock: AppClock,
    suggester: DetailSuggester,
    suggestionSettings: SuggestionSettings,
    nano: NanoInitializer,
    savedState: SavedStateHandle,
) : ViewModel() {

    private val _state = MutableStateFlow(EntryUiState())
    val state: StateFlow<EntryUiState> = _state.asStateFlow()

    private var started = false

    /** Find details and its card. It works on this same [_state], so a card and the entry it was read from change together. */
    private val suggestions = EntrySuggestions(_state, viewModelScope, journal, memory, suggester, suggestionSettings, nano, savedState, ::save, ::write)

    /**
     * Opens entry [id]. Only the first call counts, so recomposition is harmless. The route's
     * [suggest] counts once per back-stack entry: a rebuilt ViewModel finds it already handled.
     */
    fun open(id: Long, suggest: Boolean) {
        if (started) return
        started = true
        _state.update { it.copy(zone = clock.timeZone(), today = clock.today()) }
        suggestions.open(id, suggest)
        viewModelScope.launch { suggestions.followSetting() }
        // Their own collectors, not part of the entry's combine below: a name or contact change must
        // never re-emit an older entry, which would drop a Find details run that read the newer text.
        // The entry is published only once both have arrived, so its text never flashes with handles
        // unrendered ("zoe" before "Zoe") or its People card with "with" before "with · call".
        val namesArrived = CompletableDeferred<Unit>()
        val modesArrived = CompletableDeferred<Unit>()
        viewModelScope.launch {
            journal.handleNames().collect { names ->
                _state.update { it.copy(names = names) }
                namesArrived.complete(Unit)
            }
        }
        viewModelScope.launch {
            journal.contactModes(id).collect { modes ->
                _state.update { it.copy(contactModes = modes) }
                modesArrived.complete(Unit)
            }
        }
        viewModelScope.launch {
            // Follows the entry, so an edit or a delete made in the form shows on return.
            combine(journal.item(id), people.people(), memory.categories()) { item, everyone, categories ->
                Triple(item, everyone, categories)
            }.collect { (item, everyone, categories) ->
                namesArrived.await()
                modesArrived.await()
                if (item != null) suggestions.beforePublishing(item, everyone)
                _state.update {
                    if (item == null) {
                        it.copy(loaded = true, notFound = true, entry = null)
                    } else {
                        it.copy(
                            loaded = true,
                            notFound = false,
                            entry = item,
                            sentences = splitSentences(item.text),
                            people = orderPeople(item, everyone),
                            categories = categories.filterNot { c -> c.hidden },
                            card = suggestions.renamed(it.card),
                        )
                    }
                }
                suggestions.evaluate()
            }
        }
    }

    /** Asks for Find details again (after an edit was saved). */
    fun requestSuggest() = suggestions.request()

    /** Asks the on-device model for details, if a search may run now. Nothing is saved. */
    fun findDetails() = suggestions.findDetails()

    /** Saves one row of the card as [text] to [target]; the row comes back if that fails. */
    fun saveSuggestion(personId: Long, suggestion: GroundedSuggestion, text: String, target: SaveTarget) =
        suggestions.save(personId, suggestion, text, target)

    /** Drops one row from the card; nothing is saved. */
    fun dismissSuggestion(personId: Long, suggestion: GroundedSuggestion) = suggestions.removeRow(personId, suggestion)

    /** Saves [edited], one date row of the card, to the person's dates; the row comes back if that fails. */
    fun saveDate(personId: Long, suggestion: DateSuggestion, edited: DateSuggestion) = suggestions.saveDate(personId, suggestion, edited)

    /** Drops one date row from the card; nothing is saved. */
    fun dismissDate(personId: Long, suggestion: DateSuggestion) = suggestions.removeDate(personId, suggestion)

    /** The read view left the screen: a search still running stops. */
    fun stopSuggestions() = suggestions.stop()

    /** The read view is on screen: a search may run. */
    fun resumeSuggestions() = suggestions.resume()

    /** Closes the card (and stops a search still running). */
    fun dismissCard() = suggestions.dismissCard()

    fun messageShown() = _state.update { it.copy(message = null, marked = null) }

    /** The screen was left: an Undo offered again on return could take back what an edit has said since. */
    fun dropUndo() = _state.update { if (it.undoWith != null) it.copy(message = null, marked = null) else it }

    /** Someone the text only mentions was there, or called, or wrote (#421): the tap that makes it contact. */
    fun markWith(personId: Long, mode: ContactMode) {
        val entry = _state.value.entry ?: return
        if (entry.withPeople.any { it.id == personId }) return
        val name = entry.mentioned.firstOrNull { it.id == personId }?.displayName ?: return
        val with = WithPerson(personId, mode)
        val said = when (mode) {
            ContactMode.IN_PERSON -> Res.string.message_with_in_person
            ContactMode.CALL -> Res.string.message_with_call
            ContactMode.MESSAGES -> Res.string.message_with_messages
        }
        changeContact(Marked(uiText(said, name), with)) { journal.addContact(entry.id, with) }
    }

    /** Takes back the last [markWith]. */
    fun undoWith() {
        val entry = _state.value.entry ?: return
        val with = _state.value.undoWith ?: return
        changeContact(marked = null) { journal.removeContact(entry.id, with) }
    }

    /** [marked] is said only if [block] did write something. */
    private fun changeContact(marked: Marked?, block: suspend () -> DataResult<Boolean>) {
        if (_state.value.marking) return
        _state.update { it.copy(marking = true, message = null, marked = null) }
        viewModelScope.launch {
            val result = block()
            if (result is DataResult.Error) log.e { "contact not saved: ${result.throwable::class.simpleName}" }
            _state.update {
                if (result is DataResult.Success) {
                    val said = marked.takeIf { result.data }
                    it.copy(marking = false, message = said?.message, marked = said)
                } else {
                    it.copy(marking = false, message = uiText(Res.string.message_could_not_save))
                }
            }
        }
    }

    /** Reads today again (the screen calls it on each resume), so the title's day part follows midnight. */
    fun refreshToday() = _state.update { it.copy(today = clock.today()) }

    /**
     * Saves [text] (from the sheet opened on [sentence]) to [personId]: a detail sourced from this
     * entry, or a gift idea. [onResult] says whether it was saved (the sheet stays open, with its
     * draft, until it was). While a save for the same person and sentence is still writing, another
     * is refused (`onResult(false)`), so a reopened sheet cannot write it twice.
     */
    fun saveTo(
        sentence: String,
        personId: Long,
        target: SaveTarget,
        text: String,
        onResult: (saved: Boolean) -> Unit = {},
    ) = save(SaveRequest.Sentence(personId, sentence), personId, target, text, onResult)

    private fun save(
        request: SaveRequest,
        personId: Long,
        target: SaveTarget,
        text: String,
        onResult: (saved: Boolean) -> Unit,
    ) {
        val entry = _state.value.entry ?: return onResult(false)
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            _state.update { it.copy(message = InputProblem.DETAIL_BLANK.text()) }
            return onResult(false)
        }
        val name = _state.value.people.firstOrNull { it.id == personId }?.displayName
        val saved = if (name != null) uiText(Res.string.message_saved_to_person, name, target.label) else uiText(Res.string.message_saved_to, target.label)
        write(request, saved, onResult) {
            when (target) {
                is SaveTarget.Category -> memory.addDetail(personId, target.id, trimmed, sourceEntryId = entry.id)
                SaveTarget.GiftIdea -> memory.addGift(personId, trimmed, occasion = null)
            }
        }
    }

    /** Runs [block] unless [request] is still being written, then shows [saved] or why it failed. */
    private fun write(request: SaveRequest, saved: UiText, onResult: (saved: Boolean) -> Unit, block: suspend () -> DataResult<*>) {
        if (request in _state.value.savesInFlight) return onResult(false)
        _state.update { it.copy(savesInFlight = it.savesInFlight + request) }
        viewModelScope.launch {
            val result = try {
                block()
            } finally {
                _state.update { it.copy(savesInFlight = it.savesInFlight - request) }
            }
            val message = when (result) {
                is DataResult.Success -> saved

                is DataResult.Error -> {
                    log.e { "save to failed: ${result.throwable::class.simpleName}" }
                    result.throwable.refusalText(uiText(Res.string.message_could_not_save))
                }
            }
            onResult(result is DataResult.Success)
            _state.update { it.copy(message = message) }
        }
    }

    private fun orderPeople(item: TimelineItem, everyone: List<PersonSummary>): List<PersonSummary> {
        val byId = everyone.associateBy { it.id }
        val first = (item.withPeople + item.mentioned).map { it.id }.distinct().mapNotNull { byId[it] }
        val firstIds = first.map { it.id }.toSet()
        val rest = everyone.filter { it.id !in firstIds && !it.archived }.sortedBy { it.displayName.lowercase() }
        return first + rest
    }
}
