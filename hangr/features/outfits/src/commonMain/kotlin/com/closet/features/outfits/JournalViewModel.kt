package com.closet.features.outfits

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.closet.core.data.dao.CalendarDay
import com.closet.core.data.dao.LogPiece
import com.closet.core.data.dao.OutfitLogWithMeta
import com.closet.core.data.model.DailyForecast
import com.closet.core.data.model.OutfitWithItems
import com.closet.core.data.model.TemperatureUnit
import com.closet.core.data.model.WeatherCondition
import com.closet.core.data.repository.ImagePathResolver
import com.closet.core.data.repository.LogRepository
import com.closet.core.data.repository.OutfitRepository
import com.closet.core.data.repository.WeatherPreferencesRepository
import com.closet.core.data.repository.WeatherRepository
import com.closet.core.data.shortcuts.ShortcutUsageReporter
import com.closet.core.data.time.AppClock
import com.closet.core.data.util.AppError
import com.closet.core.ui.util.asUserMessage
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.yearMonth
import shared.base.result.DataResult
import shared.base.time.days
import shared.ui.text.UiText

private val logger = Logger.withTag("JournalViewModel")

/**
 * UI state for the Journal screen.
 *
 * @param currentYearMonth The month currently displayed in the calendar.
 * @param today The current date per the injected clock; drives the "today" marker and the next-month bound.
 * @param calendarDays Days in [currentYearMonth] that have at least one wear log.
 * @param selectedDate The day shown under the calendar ("YYYY-MM-DD"); null in a month without logs until one is tapped.
 * @param logs What was worn on [selectedDate]; null until it has been read.
 * @param pickerDate Non-null when the outfit picker sheet is open: the day it logs to.
 * @param editingLog Non-null when the log-edit sheet is open for this entry.
 * @param editError Why the sheet's last save failed. It is shown in the sheet, which covers the screen's own messages.
 */
data class JournalUiState(
    val currentYearMonth: YearMonth,
    val today: LocalDate,
    val calendarDays: List<CalendarDay> = emptyList(),
    val selectedDate: String? = null,
    val logs: List<JournalLog>? = null,
    val pickerDate: String? = null,
    val editingLog: OutfitLogWithMeta? = null,
    val editError: UiText? = null,
    val todayForecast: DailyForecast? = null,
    val forecastDays: List<DailyForecast> = emptyList(),
    val showForecastSheet: Boolean = false,
    val temperatureUnit: TemperatureUnit = TemperatureUnit.Celsius,
) {
    /** [forecastDays] from today on: a forecast fetched before midnight still holds yesterday. */
    val upcomingForecast: List<DailyForecast> get() = forecastDays.filter { it.date >= today }
}

/** An outfit worn on a day, with its clothes. */
data class JournalLog(val log: OutfitLogWithMeta, val pieces: List<LogPiece>)

/**
 * The day shown under [month]'s calendar: the one [picked], or else today in the current month and
 * the last day with a log ([days], in order) in an earlier one.
 */
internal fun shownDay(month: YearMonth, days: List<CalendarDay>, picked: String?, today: LocalDate): String? = when {
    picked != null && parseIsoDateOrNull(picked)?.yearMonth == month -> picked
    month == today.yearMonth -> today.toString()
    else -> days.lastOrNull()?.date
}

private data class JournalMonth(val yearMonth: YearMonth, val days: List<CalendarDay>)

/** The "Log Fit" request already acted on, in the saved state. */
private const val HANDLED_PICK = "handled_pick"

/** The day the user picked, in the saved state. */
private const val PICKED_DATE = "picked_date"

/**
 * ViewModel for the Journal screen.
 *
 * Drives a calendar view showing which days have wear logs and which are OOTD.
 * Month navigation updates [JournalUiState.calendarDays] reactively via [LogRepository].
 * Navigation past the current month is blocked — future logs cannot exist.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class JournalViewModel(
    private val shortcutUsageReporter: ShortcutUsageReporter,
    private val logRepository: LogRepository,
    private val outfitRepository: OutfitRepository,
    private val imagePathResolver: ImagePathResolver,
    private val weatherRepository: WeatherRepository,
    private val weatherPrefsRepo: WeatherPreferencesRepository,
    private val clock: AppClock,
    private val savedState: SavedStateHandle,
) : ViewModel() {

    private val initialToday = clock.today()

    /** The last day that was shown as today. */
    private var lastToday = initialToday

    /** The day the user picked, also after Android closed the app; null shows the one [shownDay] chooses. */
    private val pickedDate = savedState.getMutableStateFlow<String?>(PICKED_DATE, null)
    private val _currentYearMonth = MutableStateFlow(pickedDate.value?.let(::parseIsoDateOrNull)?.yearMonth ?: initialToday.yearMonth)
    private val _pickerDate = MutableStateFlow<String?>(null)
    private val _editingLog = MutableStateFlow<OutfitLogWithMeta?>(null)
    private val _editError = MutableStateFlow<UiText?>(null)

    /** Counts openings of the sheet, so a save that ends late never speaks in, or closes, a later one. */
    private var editSession = 0
    private val _showForecastSheet = MutableStateFlow(false)

    // Emits today's 7-day forecast whenever weather is enabled; empty list when disabled.
    // Emits emptyList() immediately so combine() is not blocked while the fetch is in-flight.
    private val forecastDays: Flow<List<DailyForecast>> =
        weatherPrefsRepo.getWeatherEnabled().flatMapLatest { enabled ->
            if (!enabled) {
                flowOf(emptyList())
            } else {
                flow {
                    emit(emptyList())
                    when (val result = weatherRepository.getForecast()) {
                        is DataResult.Success -> emit(result.data)
                        is DataResult.Error -> logger.w(result.throwable) { "forecast unavailable" }
                    }
                }
            }
        }

    private val temperatureUnit: Flow<TemperatureUnit> = weatherPrefsRepo.getTemperatureUnit()

    private val _actionError = MutableSharedFlow<UiText>(
        replay = 0,
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    /** One-shot error events emitted when a change to the journal fails. */
    val actionError: SharedFlow<UiText> = _actionError.asSharedFlow()

    // Switches to the new month's flow whenever _currentYearMonth changes.
    private val month = _currentYearMonth
        .flatMapLatest { ym -> logRepository.getCalendarDaysForMonth(ym.toString()).map { JournalMonth(ym, it) } }

    // The month, its day and that day's outfits arrive together: no day is ever shown under another month.
    private val page = combine(month, pickedDate, clock.days().onEach(::moveOnTo)) { month, picked, today ->
        JournalUiState(
            currentYearMonth = month.yearMonth,
            today = today,
            calendarDays = month.days,
            selectedDate = shownDay(month.yearMonth, month.days, picked, today),
        )
    }
        .distinctUntilChanged()
        .flatMapLatest { state ->
            if (state.selectedDate == null) {
                flowOf(state.copy(logs = emptyList()))
            } else {
                combine(
                    logRepository.getLogsByDate(state.selectedDate),
                    logRepository.getLogPiecesByDate(state.selectedDate),
                ) { logs, pieces ->
                    val byLog = pieces.groupBy { it.logId }
                    state.copy(logs = logs.map { JournalLog(it, byLog[it.id].orEmpty()) })
                }
            }
        }

    val uiState: StateFlow<JournalUiState> = combine(page, _pickerDate) { state, pickerDate ->
        state.copy(pickerDate = pickerDate)
    }.combine(_editingLog) { state, editingLog ->
        state.copy(editingLog = editingLog)
    }.combine(_editError) { state, error ->
        state.copy(editError = error)
    }.combine(forecastDays) { state, forecasts ->
        state.copy(forecastDays = forecasts)
    }.combine(_showForecastSheet) { state, show ->
        state.copy(showForecastSheet = show)
    }.combine(temperatureUnit) { state, unit ->
        state.copy(temperatureUnit = unit)
    }.map { state ->
        state.copy(todayForecast = state.forecastDays.find { it.date == state.today })
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = JournalUiState(
            currentYearMonth = initialToday.yearMonth,
            today = initialToday,
        ),
    )

    /** All saved outfits — feeds the outfit picker sheet. */
    val outfits: StateFlow<List<OutfitWithItems>> = outfitRepository.getAllOutfitsWithItems()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    fun previousMonth() {
        pickedDate.value = null
        _currentYearMonth.update { it.minus(1, DateTimeUnit.MONTH) }
    }

    /** On the 1st, a journal left open on today goes along to the new month; a day or month that was picked stays. */
    private fun moveOnTo(today: LocalDate) {
        if (pickedDate.value == null) _currentYearMonth.update { if (it == lastToday.yearMonth) today.yearMonth else it }
        lastToday = today
    }

    /** Advances to the next month. No-op if already on the current month. */
    fun nextMonth() {
        if (_currentYearMonth.value >= clock.today().yearMonth) return
        pickedDate.value = null
        _currentYearMonth.update { it.plus(1, DateTimeUnit.MONTH) }
    }

    /** Back to how the journal opens: this month, with today under it. */
    fun showToday() {
        pickedDate.value = null
        _currentYearMonth.value = clock.today().yearMonth
    }

    /** Shows [date] under the calendar. */
    fun selectDate(date: String) {
        _pickerDate.value = null
        pick(date)
    }

    /** Today isn't pinned: left open past midnight, the journal moves on to the new day. */
    private fun pick(date: String) {
        pickedDate.value = date.takeIf { it != clock.today().toString() }
    }

    /**
     * Jumps the calendar to [date]'s month and shows that day.
     * Used when deep-linking from the item wear history section.
     */
    fun navigateToDate(date: String) {
        val localDate = parseIsoDateOrNull(date)
        if (localDate == null) {
            logger.w { "navigateToDate: invalid date '$date', ignoring" }
            return
        }
        if (localDate > clock.today()) return
        _currentYearMonth.value = localDate.yearMonth
        _pickerDate.value = null
        dismissLogEdit()
        pick(date)
    }

    /** Opens the outfit picker for today, once per [request]: not again after a rotation, on coming back, or when Android restores the app. */
    fun pickOutfitForToday(request: String) {
        if (request == savedState.get<String>(HANDLED_PICK)) return
        savedState[HANDLED_PICK] = request
        val today = clock.today().toString()
        navigateToDate(today)
        _pickerDate.value = today
    }

    /** Makes [log] its day's outfit of the day (clearing any other), or no longer, if it is. */
    fun toggleOotd(log: OutfitLogWithMeta) {
        viewModelScope.launch {
            val result = if (log.isOotd == 1) logRepository.clearOotd(log.date) else logRepository.setOotd(log.id, log.date)
            if (result is DataResult.Error) handleActionError(result.throwable)
        }
    }

    /** Deletes [log] and stays on its day, also when it was the day's only one. */
    fun deleteLog(log: OutfitLogWithMeta) {
        pick(log.date)
        viewModelScope.launch {
            val result = logRepository.deleteLog(log.id)
            if (result is DataResult.Error) handleActionError(result.throwable)
        }
    }

    /** Opens the outfit picker sheet for the day shown. */
    fun openOutfitPicker() {
        _pickerDate.value = uiState.value.selectedDate
    }

    /** Closes the outfit picker without logging anything. */
    fun dismissOutfitPicker() {
        _pickerDate.value = null
    }

    /** Opens the log-edit sheet for [log]. */
    fun openLogEdit(log: OutfitLogWithMeta) {
        editSession++
        _editError.value = null
        _editingLog.value = log
    }

    /** Closes the log-edit sheet without saving. */
    fun dismissLogEdit() {
        editSession++
        _editingLog.value = null
    }

    /**
     * Saves edits to the current [editingLog]: its notes and weather condition. Nothing else changes.
     */
    fun saveLogEdit(notes: String?, weatherCondition: WeatherCondition?) {
        val log = _editingLog.value ?: return
        val session = editSession
        _editError.value = null
        viewModelScope.launch {
            val result = logRepository.updateNotesAndCondition(log.id, notes?.trim()?.ifEmpty { null }, weatherCondition)
            // After an error the sheet stays open, with what was typed.
            when {
                session != editSession -> if (result is DataResult.Error) handleActionError(result.throwable)
                result is DataResult.Error -> _editError.value = messageFor(result.throwable)
                else -> _editingLog.value = null
            }
        }
    }

    /**
     * Logs [outfitId] as worn on the day the picker was opened for, then closes it and shows that day.
     * Idempotent — no-op if the outfit was already logged for that date.
     *
     * If a cached forecast entry exists for the selected date, its temperature and
     * condition values are pre-populated on the new log. The user can still override
     * them via [openLogEdit].
     */
    fun logOutfitOnDate(outfitId: Long) {
        val date = _pickerDate.value ?: return
        val parsedDate = parseIsoDateOrNull(date) ?: return
        if (parsedDate > clock.today()) return
        viewModelScope.launch {
            val forecast = uiState.value.forecastDays.find { it.date == parsedDate }
            when (
                val result = logRepository.wearOutfitOnDate(
                    outfitId = outfitId,
                    date = date,
                    temperatureLow = forecast?.tempLow,
                    temperatureHigh = forecast?.tempHigh,
                    weatherCondition = forecast?.condition,
                    precipitationMm = forecast?.precipitationMm,
                    windSpeedKmh = forecast?.windSpeedKmh,
                )
            ) {
                is DataResult.Success -> {
                    shortcutUsageReporter.reportUsed("log_fit")
                    _pickerDate.value = null
                    // The day may be in last month by now: the picker stays open past midnight.
                    _currentYearMonth.value = parsedDate.yearMonth
                    pick(date)
                }

                is DataResult.Error -> {
                    logger.e(result.throwable) { "logOutfitOnDate: failed to log outfit $outfitId on $date" }
                    handleActionError(result.throwable)
                }
            }
        }
    }

    fun openForecastSheet() {
        _showForecastSheet.value = true
    }
    fun closeForecastSheet() {
        _showForecastSheet.value = false
    }

    /** Resolves a relative image path to an absolute path for Coil. */
    fun resolveImagePath(path: String?): String? = path?.let { imagePathResolver.absolutePath(it) }

    private fun handleActionError(throwable: Throwable) {
        viewModelScope.launch {
            _actionError.emit(messageFor(throwable))
        }
    }

    private fun messageFor(throwable: Throwable): UiText = (throwable as? AppError ?: AppError.Unexpected(throwable)).asUserMessage()
}
