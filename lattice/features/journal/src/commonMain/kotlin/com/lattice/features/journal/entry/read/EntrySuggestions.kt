package com.lattice.features.journal.entry.read

import androidx.lifecycle.SavedStateHandle
import co.touchlab.kermit.Logger
import com.lattice.core.ai.DetailSuggester
import com.lattice.core.ai.GIFT_IDEA
import com.lattice.core.ai.GroundedSuggestion
import com.lattice.core.ai.MAX_PEOPLE
import com.lattice.core.ai.MAX_SENTENCES
import com.lattice.core.ai.SuggestionRequest
import com.lattice.core.ai.ground
import com.lattice.core.ai.sentencesAbout
import com.lattice.core.ai.splitSentences
import com.lattice.core.data.model.PersonDate
import com.lattice.core.data.model.PersonRef
import com.lattice.core.data.model.PersonSummary
import com.lattice.core.data.model.TimelineItem
import com.lattice.core.data.reminders.DateMath
import com.lattice.core.data.reminders.FoundDate
import com.lattice.core.data.reminders.datesIn
import com.lattice.core.data.repository.JournalRepository
import com.lattice.core.data.repository.PersonMemoryRepository
import com.lattice.core.data.settings.SuggestionSettings
import com.lattice.core.data.tokens.TokenParser
import com.lattice.core.data.tokens.renderTokens
import com.lattice.core.data.util.InputProblem
import com.lattice.core.ui.text.text
import com.lattice.features.journal.resources.Res
import com.lattice.features.journal.resources.message_date_added
import com.lattice.features.journal.resources.message_nothing_found
import com.lattice.features.journal.resources.message_pick_category
import com.lattice.features.journal.text.text
import kotlin.concurrent.Volatile
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.toLocalDateTime
import shared.base.result.DataResult
import shared.base.result.getOrThrow
import shared.nano.NanoInitResult
import shared.nano.NanoInitializer
import shared.nano.OnDeviceAiException
import shared.ui.text.UiText
import shared.ui.text.uiText

/** A [date] found in the entry's sentence [text], with the reminder it would be saved with. */
data class DateSuggestion(
    val sentenceIndex: Int,
    val text: String,
    val date: FoundDate,
    val headsUpDays: Int? = DateMath.defaultHeadsUp(date.label),
)

/** What the card offers for one person: grounded details, and dates. */
data class PersonSuggestions(val person: PersonRef, val items: List<GroundedSuggestion>, val dates: List<DateSuggestion> = emptyList()) {
    val isEmpty: Boolean get() = items.isEmpty() && dates.isEmpty()
}

/** The Find details card under the people rows. */
sealed interface SuggestionCardState {
    data object Hidden : SuggestionCardState
    data object Loading : SuggestionCardState

    /**
     * [chosen] keeps the target a row had when its save failed and the row was put back (by person
     * id and row), so the row comes back as the user left it.
     */
    data class Ready(
        val perPerson: List<PersonSuggestions>,
        val chosen: Map<Pair<Long, GroundedSuggestion>, SaveTarget> = emptyMap(),
    ) : SuggestionCardState
    data class Failed(val message: UiText) : SuggestionCardState
}

/** Where the on-device model stands for this screen. */
enum class NanoReadiness {
    UNKNOWN,
    CHECKING,
    READY,
    UNAVAILABLE,
    ;

    /** Whether there is a model has been settled: with one a search finds details and dates, without one dates. */
    val isKnown: Boolean get() = this == READY || this == UNAVAILABLE
}

/** A line of tags, trackers or handles with no words of its own says nothing about anyone. */
private fun isOnlyTokens(sentence: String): Boolean {
    var at = 0
    for (span in TokenParser.scan(sentence)) {
        if ((at until span.start).any { sentence[it].isLetterOrDigit() }) return false
        at = span.endExclusive
    }
    return (at until sentence.length).none { sentence[it].isLetterOrDigit() }
}

/**
 * The target a suggestion starts with: the model's [category] name. "Gift idea" is the gift
 * target (that is what the prompt offers it as); null if the name matches nothing.
 */
internal fun defaultTarget(category: String, targets: List<SaveTarget>): SaveTarget? =
    if (category.equals(GIFT_IDEA, ignoreCase = true)) {
        SaveTarget.GiftIdea
    } else {
        targets.firstOrNull { it is SaveTarget.Category && it.name.equals(category, ignoreCase = true) }
    }

/**
 * The key in the ViewModel's own [SavedStateHandle] recording that the route's `suggest` flag was
 * acted on, so a ViewModel rebuilt for the same back-stack entry (process death, restored back
 * stack) does not run Find details again.
 */
internal const val ROUTE_SUGGEST_HANDLED = "route_suggest_handled"

private val log = Logger.withTag("EntryRead")

/** What a Find details run depends on: the text, who is with or mentioned, and when it was ("the 12th" counts from there). */
private data class EntryKey(val text: String, val with: List<Long>, val mentioned: List<Long>, val at: Instant)

// Ids sorted by id: the item lists people by name, so renaming someone must not count as a change.
private fun TimelineItem.key() = EntryKey(text, withPeople.map { it.id }.sorted(), mentioned.map { it.id }.sorted(), occurredAt)

/** At most this many details, and this many dates, are kept per person. */
private const val MAX_PER_PERSON = 3

/** Shown when a search ends with nothing to suggest (no people, or no grounded answer). */
internal val NOTHING_FOUND: UiText = uiText(Res.string.message_nothing_found)

/**
 * Find details on the read view: when a search may run, the search itself, and the card with its rows.
 * [EntryViewModel] owns it and shares its [_state], because the order matters: a changed entry and the
 * end of its card, or a rename and the names on a card, must reach the screen in one step. [write] saves
 * a detail or a gift idea, and [writeDate] runs any other save.
 */
internal class EntrySuggestions(
    private val _state: MutableStateFlow<EntryUiState>,
    private val scope: CoroutineScope,
    private val journal: JournalRepository,
    private val memory: PersonMemoryRepository,
    private val suggester: DetailSuggester,
    private val settings: SuggestionSettings,
    private val nano: NanoInitializer,
    private val savedState: SavedStateHandle,
    private val write: (request: SaveRequest, personId: Long, target: SaveTarget, text: String, onResult: (saved: Boolean) -> Unit) -> Unit,
    private val writeDate: (request: SaveRequest, saved: UiText, onResult: (saved: Boolean) -> Unit, block: suspend () -> DataResult<*>) -> Unit,
) {
    private var findJob: Job? = null

    /** A search is on its way and its card is not out yet. The card alone doesn't say so: a search for dates only shows nothing. */
    private var searching = false

    /** Somebody asked for the search in progress. */
    private var askedFor = false
    private var entryId: Long? = null

    /** What the current card (or search) was built from; null when there is none. */
    private var runKey: EntryKey? = null

    /** The entry as last observed. */
    private var lastSeen: EntryKey? = null

    /**
     * Bumped whenever the card is replaced or closed (a new search, a dismiss, an entry change).
     * A failed save puts its row back only into the card it came from.
     */
    private var cardGeneration = 0

    private fun setCard(card: SuggestionCardState) {
        cardGeneration++
        _state.update { it.copy(card = card) }
    }

    /** The entry [id] was opened. The route's [suggest] counts once per back-stack entry: a rebuilt view model finds it already handled. */
    fun open(id: Long, suggest: Boolean) {
        entryId = id
        val routeSuggest = suggest && savedState.get<Boolean>(ROUTE_SUGGEST_HANDLED) != true
        _state.update { it.copy(suggest = routeSuggest) }
    }

    /** Follows the Suggestions setting, and Nano while it is on. Runs until cancelled. */
    suspend fun followSetting() {
        // Nano is checked (and prepared) only while suggestions are on.
        // An unreadable setting counts as off here (no Find details); the Suggestions page reports it.
        settings.enabled.catch { e ->
            if (e is CancellationException) throw e
            log.w { "suggestion setting unreadable: ${e::class.simpleName}" }
            emit(false)
        }.distinctUntilChanged().collectLatest { on ->
            _state.update { it.copy(suggestionsEnabled = on, nano = if (on) NanoReadiness.CHECKING else NanoReadiness.UNKNOWN) }
            // Turned off: stop a search still running and close the card (Try again included).
            if (!on && (findJob != null || _state.value.card != SuggestionCardState.Hidden)) dismissCard()
            evaluate()
            if (on) watchNano()
        }
    }

    /** [item] is about to be shown, with the names of [everyone]. Call it before the state publishes them. */
    fun beforePublishing(item: TimelineItem, everyone: List<PersonSummary>) {
        // A search finishing concurrently publishes its card with a compare-and-set that reads this
        // map inside the update: if the entry's update lands first, the search retries and reads the
        // new names; if the search lands first, the entry's update renames its card.
        currentPeople = everyone.associate { it.id to PersonRef(it.id, it.displayName) }
        // Whoever sees the changed text also sees the old card gone, and a failed save can no longer
        // put a row back beside it.
        dropCardIfEntryChanged(item)
    }

    /**
     * The card (or the search in progress, or a save from it) belongs to the text and people it
     * read. If the entry now differs, it is cancelled and hidden, not re-run: an edit save asks again on its own,
     * and any other change is not a request for suggestions.
     *
     * After an edit save the people list can arrive before the edited entry does, with the entry as it was. The search
     * has read the edited text by then, so the same entry as last time says nothing about it.
     */
    private fun dropCardIfEntryChanged(item: TimelineItem) {
        val seen = item.key()
        if (seen == lastSeen) return
        lastSeen = seen
        val key = runKey ?: return
        if (seen == key) return
        // Even when the card is hidden (its last row is being saved): this bumps the generation,
        // so a failed save cannot put a row for the old text back beside the changed entry.
        findJob?.cancel()
        findJob = null
        runKey = null
        setCard(SuggestionCardState.Hidden)
    }

    /** The entry's people as last observed, by id: the names a card shows. */
    @Volatile private var currentPeople: Map<Long, PersonRef> = emptyMap()

    /** [person] under their current name (a rename after the search read them). */
    private fun current(person: PersonRef): PersonRef = currentPeople[person.id] ?: person

    /**
     * A kept card names each person as they were when the search ran; after a rename it shows
     * the current name. Not a new card: the generation stays, so a pending save still matches.
     * A search still running and a row put back by a failed save take the names from
     * [currentPeople] too. Returns [card] itself when no name changed.
     */
    fun renamed(card: SuggestionCardState): SuggestionCardState {
        if (card !is SuggestionCardState.Ready) return card
        val renamed = card.perPerson.map { group -> group.copy(person = current(group.person)) }
        return if (renamed == card.perPerson) card else card.copy(perPerson = renamed)
    }

    private suspend fun watchNano() {
        try {
            nano.initNanoFlow().collect { result ->
                val readiness = when (result) {
                    is NanoInitResult.Success -> NanoReadiness.READY
                    is NanoInitResult.Downloading -> NanoReadiness.CHECKING
                    is NanoInitResult.Failed, NanoInitResult.NotSupported -> NanoReadiness.UNAVAILABLE
                }
                _state.update { it.copy(nano = readiness) }
                evaluate()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.w { "nano init failed: ${e::class.simpleName}" }
            _state.update { it.copy(nano = NanoReadiness.UNAVAILABLE) }
            evaluate()
        }
    }

    /**
     * Acts on a pending suggest flag once everything needed to decide is known and the read view
     * is on screen: runs Find details when suggestions are on (without Nano for dates only, and silently); otherwise
     * drops the flag (no card, no retry). Off screen the flag waits for [resume].
     */
    fun evaluate() {
        val s = _state.value
        if (!s.suggest || !s.loaded || s.entry == null) return
        if (!onScreen) return
        val enabled = s.suggestionsEnabled ?: return
        if (enabled && !s.nano.isKnown) return
        suggestHandled()
        if (enabled) search(quiet = s.nano != NanoReadiness.READY)
    }

    /** Asks for Find details again (after an edit was saved). */
    fun request() {
        _state.update { it.copy(suggest = true) }
        evaluate()
    }

    /** The suggest flag was acted on: clear it here and in the saved state, so it never runs twice. */
    private fun suggestHandled() {
        savedState[ROUTE_SUGGEST_HANDLED] = true
        _state.update { it.copy(suggest = false) }
    }

    /**
     * Asks the on-device model for details about the entry's people ("with" first, then
     * mentioned; at most [MAX_PEOPLE]), one person at a time, over the first [MAX_SENTENCES]
     * sentences. Every answer is grounded in those same sentences, minus what the person already
     * has. Dates are found without the model ([datesIn]), so a phone that has none still gets those.
     * Nothing is saved here. Leaving the screen cancels it.
     */
    fun findDetails() = search(quiet = false)

    /** [quiet]: nobody asked for this search, so one that finds nothing doesn't say so. */
    private fun search(quiet: Boolean) {
        val id = entryId ?: return
        val s = _state.value
        // Only while suggestions are on and Nano is settled (a stale Try again must not reach the model).
        if (s.entry == null || s.suggestionsEnabled != true || !s.nano.isKnown) return
        val withModel = s.nano == NanoReadiness.READY
        // Never while the read view is off screen (paused): suggestions only run with Lattice on screen.
        if (!onScreen) return
        val categories = s.suggestionCategories
        findJob?.cancel()
        runKey = null
        // Dates alone are found at once: no "Finding details…" flashing by.
        setCard(if (withModel) SuggestionCardState.Loading else SuggestionCardState.Hidden)
        searching = true
        askedFor = !quiet
        findJob = scope.launch {
            // Read the row afresh rather than trusting the state: after an edit save, the
            // observed flow may not have re-emitted the edited row yet. The save has committed
            // before the read view is asked again, so this read sees it.
            val entry = journal.item(id).first()
            if (entry == null) {
                searching = false
                setCard(SuggestionCardState.Hidden)
                return@launch
            }
            val key = entry.key()
            runKey = key
            val sentences = splitSentences(entry.text).take(MAX_SENTENCES)
            val everyone = (entry.withPeople + entry.mentioned).distinctBy { it.id }
            val persons = everyone.take(MAX_PEOPLE)
            // Why the model gave no details, when there are dates to show all the same.
            var modelFailure: OnDeviceAiException.Reason? = null
            val card = try {
                val asked = shownNow()
                // Everyone counts for who a sentence is about, also those past the first few.
                val about = sentencesAbout(entry.text, everyone.map { it.displayName }, asked)
                val dates = persons.mapIndexed { i, person -> findDates(entry, sentences.map(asked), about[i], person, everyone - person) }
                val answers = persons.mapIndexed { i, person ->
                    val mine = about[i].filterTo(HashSet()) { it < sentences.size && !isOnlyTokens(sentences[it]) }
                    val request = SuggestionRequest(sentences, person.displayName, categories, sentences.map(asked), mine, s.builtinCategories)
                    val raw = if (!withModel || modelFailure != null) {
                        emptyList()
                    } else {
                        try {
                            suggester.suggest(request)
                        } catch (e: OnDeviceAiException) {
                            if (dates.all { it.isEmpty() }) throw e
                            modelFailure = e.reason
                            emptyList()
                        }
                    }
                    // A sentence offered as a date is not offered as a detail as well.
                    request to raw.filterNot { r -> dates[i].any { it.sentenceIndex == r.sentenceIndex } }
                }
                // Checked against the raw sentences, and shown (and saved) as the entry shows them: no raw
                // token. The names are read after the model ran, so a handle added meanwhile renders too.
                val shown = sentences.map(shownNow())
                val found = persons.mapIndexedNotNull { i, person ->
                    val (request, raw) = answers[i]
                    val existing = memory.existingTexts(person.id).getOrThrow()
                    val worded = raw.filterNot { r -> sentences.getOrNull(r.sentenceIndex)?.let(::isOnlyTokens) == true }
                    val kept = ground(request.copy(readable = shown), worded, existing = existing, max = MAX_PER_PERSON)
                    PersonSuggestions(person, kept, dates[i].map { it.copy(text = shown[it.sentenceIndex]) }).takeUnless { it.isEmpty }
                }
                if (found.isEmpty()) SuggestionCardState.Hidden else SuggestionCardState.Ready(found)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Never log the entry, the prompt or the answers: only what kind of failure it was.
                val reason = (e as? OnDeviceAiException)?.reason
                log.w { "find details failed: ${reason ?: e::class.simpleName}" }
                SuggestionCardState.Failed((reason ?: OnDeviceAiException.Reason.FAILED).text())
            }
            // The entry changed while the model ran: these suggestions describe text that is gone.
            val stale = journal.item(id).first()?.key() != key
            if (stale) log.d { "find details result dropped: entry changed" }
            runKey = if (stale) null else key
            // A rename while the search ran: the names are read inside the update, so a rename
            // published meanwhile makes it retry with them (see the people collector).
            cardGeneration++
            searching = false
            _state.update { s -> s.copy(card = if (stale) SuggestionCardState.Hidden else renamed(card)) }
            // The card showed "Finding details…": an empty answer must not just vanish.
            // A message still waiting (a failed save, say) matters more and is not replaced.
            modelFailure?.let { reason ->
                log.w { "find details: dates only, $reason" }
                if (!stale) _state.update { it.copy(message = it.message ?: reason.text()) }
            }
            if (!stale && !quiet && card == SuggestionCardState.Hidden) _state.update { it.copy(message = it.message ?: NOTHING_FOUND) }
        }
    }

    /** The dates in [about], [person]'s sentences of [shown], minus what is on their page already. */
    private suspend fun findDates(entry: TimelineItem, shown: List<String>, about: Set<Int>, person: PersonRef, others: List<PersonRef>): List<DateSuggestion> {
        val state = _state.value
        val written = entry.occurredAt.toLocalDateTime(state.zone).date
        val found = about.sorted().filter { it in shown.indices }.flatMap { i ->
            datesIn(shown[i], person.displayName, others.map { it.displayName }, written, state.today).map { DateSuggestion(i, shown[i], it) }
        }.distinctBy { it.date }
        if (found.isEmpty()) return found
        val known = memory.memory(person.id).first().dates.map { it.date }
        return found.filterNot { suggestion -> known.any { it.covers(suggestion.date) } }.take(MAX_PER_PERSON)
    }

    /** Whether [found] is on the page already: the same day, or a birthday, of which there is one. */
    private fun PersonDate.covers(found: FoundDate): Boolean {
        // A party on the birthday is a date of its own.
        val sameDay = month == found.month && day == found.day && repeatsYearly == found.repeatsYearly && (repeatsYearly || year == found.year)
        return sameDay || (DateMath.isBirthday(label) && DateMath.isBirthday(found.label))
    }

    /** Turns a raw sentence into what the entry shows for it, with the names as they are now: whole ones, because "Mom" tells nobody who it is. */
    private suspend fun shownNow(): (String) -> String {
        val names = journal.fullNames().first()
        return { renderTokens(it, names).text }
    }

    /**
     * Saves [suggestion] for [personId] as [text] to [target], then removes its row. The detail's
     * source is this entry. If the write fails, the row comes back with the submitted text and
     * target, but only into the same card: if the card was closed or replaced meanwhile, only
     * the message shows.
     */
    fun save(personId: Long, suggestion: GroundedSuggestion, text: String, target: SaveTarget) {
        val valid = when (target) {
            SaveTarget.GiftIdea -> target

            is SaveTarget.Category -> _state.value.categories.firstOrNull { it.id == target.id }
                ?.let { SaveTarget.Category(it.id, it.name) }
        }
        if (valid == null) {
            _state.update { it.copy(message = uiText(Res.string.message_pick_category)) }
            return
        }
        // Remove the row before the write starts so a second tap on it cannot save it twice; an
        // error puts it back so nothing is lost.
        val group = (_state.value.card as? SuggestionCardState.Ready)?.perPerson
            ?.firstOrNull { it.person.id == personId && suggestion in it.items } ?: return
        if (text.trim().isEmpty()) {
            _state.update { it.copy(message = InputProblem.DETAIL_BLANK.text()) }
            return
        }
        val request = SaveRequest.Suggestion(personId, suggestion)
        if (request in _state.value.savesInFlight) return
        removeRow(personId, suggestion)
        val generation = cardGeneration
        val draft = suggestion.copy(text = text)
        write(request, personId, valid, text) { saved ->
            if (!saved && generation == cardGeneration) restoreRow(group.person, draft, valid)
        }
    }

    /**
     * Saves [edited], what became of the row [suggestion], to [personId]'s dates and removes the row. If the write
     * fails it comes back as edited, under the same rule as a detail's.
     */
    fun saveDate(personId: Long, suggestion: DateSuggestion, edited: DateSuggestion) {
        val group = (_state.value.card as? SuggestionCardState.Ready)?.perPerson
            ?.firstOrNull { it.person.id == personId && suggestion in it.dates } ?: return
        val request = SaveRequest.Date(personId, suggestion)
        if (request in _state.value.savesInFlight) return
        removeDate(personId, suggestion)
        val generation = cardGeneration
        val date = edited.date
        val done: (Boolean) -> Unit = { saved -> if (!saved && generation == cardGeneration) restoreDate(group.person, edited) }
        writeDate(request, uiText(Res.string.message_date_added, current(group.person).displayName, date.label), done) {
            memory.addDate(personId, date.label, date.month, date.day, date.year, date.repeatsYearly, edited.headsUpDays)
        }
    }

    private fun restoreDate(saved: PersonRef, row: DateSuggestion) = _state.update { s ->
        val person = current(saved)
        val ready = s.card as? SuggestionCardState.Ready
        val groups = ready?.perPerson.orEmpty()
        val merged = if (groups.any { it.person.id == person.id }) {
            groups.map { if (it.person.id == person.id && row !in it.dates) it.copy(dates = it.dates + row) else it }
        } else {
            groups + PersonSuggestions(person, emptyList(), listOf(row))
        }
        s.copy(card = SuggestionCardState.Ready(merged, ready?.chosen.orEmpty()))
    }

    /** Drops one date row from the card; nothing is saved. */
    fun removeDate(personId: Long, suggestion: DateSuggestion) = _state.update { s ->
        val card = s.card as? SuggestionCardState.Ready ?: return@update s
        val left = card.perPerson.map { if (it.person.id == personId) it.copy(dates = it.dates - suggestion) else it }.filterNot { it.isEmpty }
        s.copy(card = if (left.isEmpty()) SuggestionCardState.Hidden else card.copy(perPerson = left))
    }

    private fun restoreRow(saved: PersonRef, row: GroundedSuggestion, target: SaveTarget) = _state.update { s ->
        // A rename while the write ran: the row comes back under the current name.
        val person = current(saved)
        val ready = s.card as? SuggestionCardState.Ready
        val groups = ready?.perPerson.orEmpty()
        val merged = if (groups.any { it.person.id == person.id }) {
            groups.map { if (it.person.id == person.id && row !in it.items) it.copy(items = it.items + row) else it }
        } else {
            groups + PersonSuggestions(person, listOf(row))
        }
        val chosen = ready?.chosen.orEmpty() + ((person.id to row) to target)
        s.copy(card = SuggestionCardState.Ready(merged, chosen))
    }

    /**
     * The read view left the screen (no longer resumed): suggestions only run while Lattice is on
     * screen, so a search still running is cancelled. Its card shows the background message with
     * Try again; nothing restarts on its own. A card that is not searching is left as it is.
     */
    fun stop() {
        onScreen = false
        // A request already waiting (for Nano, or for the screen) when it pauses is dropped, not
        // run later. One that arrives while paused (an edit was saved) waits for resume.
        if (_state.value.suggest) suggestHandled()
        val job = findJob ?: return
        if (!job.isActive) return
        // The search publishes its card and then still has a step to run (the "nothing found"
        // message): once the card is out it is left to finish, and only a search still running stops.
        if (!searching) return
        job.cancel()
        findJob = null
        runKey = null
        searching = false
        // A search nobody asked for showed nothing, so its end says nothing either.
        setCard(if (askedFor) SuggestionCardState.Failed(OnDeviceAiException.Reason.BACKGROUND_BLOCKED.text()) else SuggestionCardState.Hidden)
    }

    /**
     * The read view is on screen (resumed): Find details and Try again may run, and a request that
     * arrived while it was not (the route flag before the first resume, an edit save) runs now.
     * A search stopped by [stop] does not restart on its own.
     */
    fun resume() {
        onScreen = true
        evaluate()
    }

    /** True only while the read view is resumed: false until the first [resume], and after [stop]. */
    private var onScreen = false

    /** Closes the card (and stops a search still running). */
    fun dismissCard() {
        findJob?.cancel()
        findJob = null
        runKey = null
        setCard(SuggestionCardState.Hidden)
    }

    /** Drops one row from the card; nothing is saved. */
    fun removeRow(personId: Long, suggestion: GroundedSuggestion) = _state.update { s ->
        val card = s.card as? SuggestionCardState.Ready ?: return@update s
        val left = card.perPerson.mapNotNull { p ->
            if (p.person.id != personId) {
                p
            } else {
                p.copy(items = p.items - suggestion).takeUnless { it.isEmpty }
            }
        }
        val chosen = card.chosen - (personId to suggestion)
        s.copy(card = if (left.isEmpty()) SuggestionCardState.Hidden else SuggestionCardState.Ready(left, chosen))
    }
}
