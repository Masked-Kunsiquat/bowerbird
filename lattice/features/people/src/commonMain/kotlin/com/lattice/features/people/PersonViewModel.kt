package com.lattice.features.people

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lattice.core.data.db.GiftStatus
import com.lattice.core.data.insights.InsightsRepository
import com.lattice.core.data.insights.PersonLine
import com.lattice.core.data.model.PersonMemory
import com.lattice.core.data.model.PersonPage
import com.lattice.core.data.model.PersonSummary
import com.lattice.core.data.model.RelationshipLabel
import com.lattice.core.data.model.Relationships
import com.lattice.core.data.repository.JournalRepository
import com.lattice.core.data.repository.OldNamesRepository
import com.lattice.core.data.repository.PeopleRepository
import com.lattice.core.data.repository.PersonMemoryRepository
import com.lattice.core.data.repository.RelationshipRepository
import com.lattice.core.data.repository.ReminderRepository
import com.lattice.core.data.repository.StayInTouchView
import com.lattice.core.data.settings.NotThem
import com.lattice.core.data.settings.OldNamesSettings
import com.lattice.core.data.time.AppClock
import com.lattice.core.data.util.AppError
import com.lattice.core.ui.text.refusalText
import com.lattice.features.people.page.PersonActions
import com.lattice.features.people.resources.Res
import com.lattice.features.people.resources.nickname_taken
import com.lattice.features.people.resources.people_could_not_archive
import com.lattice.features.people.resources.people_could_not_delete
import com.lattice.features.people.resources.people_could_not_save
import com.lattice.features.people.resources.people_could_not_unarchive
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDate
import shared.base.result.DataResult
import shared.ui.text.UiText
import shared.ui.text.uiText

/**
 * [page] is null before [loaded], and again once the person is deleted. [memory],
 * [relationships] and [stayInTouch] come from their own repositories; [stayInTouch] is null
 * when it is off. [allLabels] (every label) and [others] (everyone else) feed the label and link
 * pickers.
 */
data class PersonUiState(
    val page: PersonPage? = null,
    val memory: PersonMemory? = null,
    val relationships: Relationships? = null,
    val stayInTouch: StayInTouchView? = null,
    val allLabels: List<RelationshipLabel> = emptyList(),
    val others: List<PersonSummary> = emptyList(),
    /** Handle to shown name, for the names in the entry rows. */
    val names: Map<String, String> = emptyMap(),
    /** A nickname just saved that older entries hold, to say once. */
    val foundNickname: FoundNickname? = null,
    val loaded: Boolean = false,
)

/** The nickname [name] stands in this many older [entries], not linked. */
data class FoundNickname(val name: String, val entries: Int)

class PersonViewModel(
    private val people: PeopleRepository,
    private val journal: JournalRepository,
    private val memoryRepo: PersonMemoryRepository,
    private val relationshipRepo: RelationshipRepository,
    private val reminders: ReminderRepository,
    private val insights: InsightsRepository,
    private val clock: AppClock,
    private val oldNames: OldNamesRepository? = null,
    private val oldNamesSettings: OldNamesSettings? = null,
) : ViewModel(), PersonActions {
    /** Survives a rotation, so a save that finishes after it still closes its dialog. */
    val dialogSaves = DialogSaves()

    private val personId = MutableStateFlow<Long?>(null)
    private val foundNickname = MutableStateFlow<FoundNickname?>(null)
    private val _today = MutableStateFlow(clock.today())

    /** The day "in N days", ages and new gift dates are counted from; see [refreshDay]. */
    val today: StateFlow<LocalDate> = _today.asStateFlow()

    /** Points the ViewModel at a person; the screen calls it with its route id. */
    fun open(id: Long) {
        personId.value = id
    }

    /**
     * Re-reads today. The repository flows don't tick at midnight, so the screen calls this on
     * resume; a new day re-collects the page and recomputes "in N days" and "due".
     */
    fun refreshDay() {
        _today.value = clock.today()
        reads.update { it + 1 }
    }

    /** Bumped on each resume (the first included), so the mood line reads again: a new check-in may have changed it. */
    private val reads = MutableStateFlow(0)

    /**
     * The "Days with them" mood line (#58): read once per resume, the first one included (the screen's
     * resume effect runs on open), and never again on re-subscription, so a return reads it once. A
     * failed read shows no line; it is an aside, and the rest of the page stands.
     */
    val moodLine: StateFlow<PersonLine> = combine(personId.filterNotNull(), reads.filter { it > 0 }) { id, _ -> id }
        // map, not mapLatest: the reads run one after another, and resumes are rare.
        .map { id -> (insights.personLine(id, clock.today()) as? DataResult.Success)?.data ?: PersonLine.None }
        .stateIn(viewModelScope, SharingStarted.Eagerly, PersonLine.None)

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<PersonUiState> = combine(personId.filterNotNull(), _today) { id, _ -> id }
        .flatMapLatest { id ->
            val pickers = combine(relationshipRepo.labels(), people.people(), journal.handleNames()) { labels, everyone, names ->
                Triple(labels, everyone.filter { it.id != id }, names)
            }
            combine(
                people.page(id),
                memoryRepo.memory(id),
                relationshipRepo.relationships(id),
                reminders.stayInTouch(id),
                pickers,
            ) { page, memory, relationships, touch, (labels, others, names) ->
                PersonUiState(page, memory, relationships, touch, labels, others, names, loaded = true)
            }
        }
        .combine(foundNickname) { page, found -> page.copy(foundNickname = found) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PersonUiState())

    private val _editError = MutableStateFlow<EditError?>(null)
    val editError: StateFlow<EditError?> = _editError.asStateFlow()

    override fun clearEditError() {
        _editError.value = null
    }

    /**
     * Renames the person and makes [handle] primary. [onDone] answers whether it saved; when it did not,
     * [editError] says why (a bad name or a taken handle), and the dialog may try again (#141).
     */
    override fun save(name: String, handle: String, onDone: (saved: Boolean) -> Unit) {
        val id = personId.value ?: return
        _editError.value = validateEdit(name, handle)
        if (_editError.value != null) return onDone(false)
        viewModelScope.launch {
            // One at a time, in the order they were confirmed: a rename from a reopened dialog waits for
            // the one still running, so the last name confirmed is the one kept.
            val result = renameLock.withLock { people.rename(id, name, handle) }
            _editError.value = result.editErrorOrNull()
            onDone(result is DataResult.Success)
        }
    }

    private val renameLock = Mutex()

    private val _message = MutableStateFlow<UiText?>(null)

    /** A one-line failure for the screen to show, or null. */
    val message: StateFlow<UiText?> = _message.asStateFlow()

    fun clearMessage() {
        _message.value = null
    }

    override fun setArchived(archived: Boolean) {
        val id = personId.value ?: return
        viewModelScope.launch {
            if (people.setArchived(id, archived) is DataResult.Error) {
                _message.value = if (archived) uiText(Res.string.people_could_not_archive) else uiText(Res.string.people_could_not_unarchive)
            }
        }
    }

    /** Deletes the person; their entries stay. The page flow then emits null and the screen leaves. */
    override fun delete() {
        val id = personId.value ?: return
        viewModelScope.launch {
            if (people.delete(id) is DataResult.Error) _message.value = uiText(Res.string.people_could_not_delete)
        }
    }

    // --- Memory ---

    private fun perform(fallback: UiText, onDone: (saved: Boolean) -> Unit = {}, step: suspend () -> DataResult<*>) =
        performStep(_message, fallback, onDone, step)

    private val addLock = Mutex()

    /**
     * An Add save (detail, date or gift): one at a time, a second waiting for the first and then
     * running, so it always answers its dialog (#139). A double tap within one dialog never gets
     * here twice: the page lets each dialog start one save at a time.
     */
    private fun performAdd(fallback: UiText, onDone: (saved: Boolean) -> Unit, step: suspend () -> DataResult<*>) =
        perform(fallback, onDone) { addLock.withLock { step() } }

    private inline fun withPerson(block: (Long) -> Unit) {
        personId.value?.let(block)
    }

    override fun addNickname(name: String, onDone: (saved: Boolean) -> Unit) = withPerson { id ->
        saveNickname(id, name, onDone) { people.addNickname(id, name) }
    }

    override fun changeNickname(handle: String, name: String, onDone: (saved: Boolean) -> Unit) = withPerson { id ->
        saveNickname(id, name, onDone) { people.changeNickname(id, handle, name) }
    }

    override fun removeNickname(handle: String) = withPerson { id ->
        forgetFound()
        perform(uiText(Res.string.people_could_not_delete)) { people.removeNickname(id, handle) }
    }

    override fun foundNicknameShown() {
        foundNickname.value = null
    }

    private fun saveNickname(id: Long, name: String, onDone: (saved: Boolean) -> Unit, step: suspend () -> DataResult<Unit>) {
        forgetFound()
        viewModelScope.launch {
            val result = addLock.withLock { step() }
            if (result is DataResult.Error) {
                val taken = result.throwable is AppError.ValidationError.HandleTaken
                _message.value = if (taken) uiText(Res.string.nickname_taken) else result.throwable.refusalText(uiText(Res.string.people_could_not_save))
            }
            onDone(result is DataResult.Success)
            if (result is DataResult.Success) {
                // The last one saved is the one that is told.
                looking?.cancel()
                looking = viewModelScope.launch { foundNickname.value = lookFor(id, name.trim().replace(spaces, " ")) }
            }
        }
    }

    private var looking: Job? = null
    private val spaces = Regex("\\s+")

    private fun forgetFound() {
        looking?.cancel()
        foundNickname.value = null
    }

    /** Only an aside: a journal that can't be read says nothing here. */
    private suspend fun lookFor(id: Long, name: String): FoundNickname? {
        val found = oldNames?.named()?.catch { if (it is CancellationException) throw it }?.firstOrNull()?.firstOrNull { it.person.id == id } ?: return null
        val turnedDown = oldNamesSettings?.turnedDown?.catch { if (it is CancellationException) throw it }?.firstOrNull() ?: return null
        val entries = found.entries.count { entry ->
            entry.sentence.substring(entry.name).equals(name, ignoreCase = true) && NotThem(entry.entryId, entry.createdAt, id) !in turnedDown
        }
        return if (entries == 0) null else FoundNickname(name, entries)
    }

    override fun addDetail(categoryId: Long, text: String, onDone: (saved: Boolean) -> Unit) = withPerson { id ->
        performAdd(uiText(Res.string.people_could_not_save), onDone) { memoryRepo.addDetail(id, categoryId, text) }
    }

    override fun editDetail(id: Long, text: String, categoryId: Long, onDone: (saved: Boolean) -> Unit) =
        perform(uiText(Res.string.people_could_not_save), onDone) { memoryRepo.editDetail(id, text, categoryId) }

    override fun deleteDetail(id: Long) = perform(uiText(Res.string.people_could_not_delete)) { memoryRepo.deleteDetail(id) }

    override fun addDate(
        label: String,
        month: Int,
        day: Int,
        year: Int?,
        repeatsYearly: Boolean,
        headsUpDays: Int?,
        onDone: (saved: Boolean) -> Unit,
    ) = withPerson { id ->
        performAdd(uiText(Res.string.people_could_not_save), onDone) { memoryRepo.addDate(id, label, month, day, year, repeatsYearly, headsUpDays) }
    }

    override fun editDate(
        id: Long,
        label: String,
        month: Int,
        day: Int,
        year: Int?,
        repeatsYearly: Boolean,
        headsUpDays: Int?,
        onDone: (saved: Boolean) -> Unit,
    ) = perform(uiText(Res.string.people_could_not_save), onDone) { memoryRepo.editDate(id, label, month, day, year, repeatsYearly, headsUpDays) }

    override fun deleteDate(id: Long) = perform(uiText(Res.string.people_could_not_delete)) { memoryRepo.deleteDate(id) }

    override fun addGift(text: String, occasion: String?, onDone: (saved: Boolean) -> Unit) = withPerson { id ->
        performAdd(uiText(Res.string.people_could_not_save), onDone) { memoryRepo.addGift(id, text, occasion) }
    }

    /** Text, occasion, status and both dates as the dialog shows them, in one write. */
    override fun editGift(
        id: Long,
        text: String,
        occasion: String?,
        status: GiftStatus,
        boughtOn: LocalDate?,
        givenOn: LocalDate?,
        onDone: (saved: Boolean) -> Unit,
    ) = perform(uiText(Res.string.people_could_not_save), onDone) { memoryRepo.updateGift(id, text, occasion, status, boughtOn, givenOn) }

    override fun setGiftStatus(id: Long, status: GiftStatus) =
        perform(uiText(Res.string.people_could_not_save)) { memoryRepo.setGiftStatus(id, status) }

    override fun deleteGift(id: Long) = perform(uiText(Res.string.people_could_not_delete)) { memoryRepo.deleteGift(id) }

    /** Up to three given gifts, for the gift dialog's hint. */
    override suspend fun givenBefore(): List<String> {
        val id = personId.value ?: return emptyList()
        return (memoryRepo.givenBefore(id) as? DataResult.Success)?.data ?: emptyList()
    }

    // --- Relationships and stay in touch ---

    override fun setLabels(labelIds: Set<Long>, onDone: (saved: Boolean) -> Unit) = withPerson { id ->
        perform(uiText(Res.string.people_could_not_save), onDone) { relationshipRepo.setPersonLabels(id, labelIds) }
    }

    override fun link(otherId: Long, otherIs: String, personIsToOther: String, onDone: (saved: Boolean) -> Unit) = withPerson { id ->
        perform(uiText(Res.string.people_could_not_save), onDone) { relationshipRepo.link(id, otherId, otherIs, personIsToOther) }
    }

    override fun editLink(linkId: Long, otherIs: String, personIsToOther: String, onDone: (saved: Boolean) -> Unit) = withPerson { id ->
        perform(uiText(Res.string.people_could_not_save), onDone) { relationshipRepo.editLink(linkId, id, otherIs, personIsToOther) }
    }

    override fun unlink(linkId: Long) = perform(uiText(Res.string.people_could_not_delete)) { relationshipRepo.unlink(linkId) }

    /** Null turns it off ("Stop for Sam"). */
    override fun setStayInTouch(weeks: Int?, onDone: (saved: Boolean) -> Unit) = withPerson { id ->
        perform(uiText(Res.string.people_could_not_save), onDone) { reminders.setStayInTouch(id, weeks) }
    }
}
