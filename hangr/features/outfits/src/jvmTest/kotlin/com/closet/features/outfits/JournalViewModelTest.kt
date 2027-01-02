package com.closet.features.outfits

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.closet.core.data.dao.CalendarDay
import com.closet.core.data.dao.LogPiece
import com.closet.core.data.dao.OutfitLogWithMeta
import com.closet.core.data.model.DailyForecast
import com.closet.core.data.model.TemperatureUnit
import com.closet.core.data.model.WeatherCondition
import com.closet.core.data.repository.ImagePathResolver
import com.closet.core.data.repository.LogRepository
import com.closet.core.data.repository.OutfitRepository
import com.closet.core.data.repository.WeatherPreferencesRepository
import com.closet.core.data.repository.WeatherRepository
import com.closet.core.data.shortcuts.ShortcutUsageReporter
import com.closet.core.data.time.AppClock
import com.closet.core.data.time.FixedAppClock
import com.closet.core.data.util.AppError
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.YearMonth
import kotlinx.datetime.toKotlinLocalDate
import shared.base.result.DataResult
import shared.ui.text.UiText

/**
 * Forecast lookups in [JournalViewModel] match core/data's kotlinx [DailyForecast.date]
 * against the feature's dates. Both sides are kotlinx [LocalDate]; these pin that they are compared in one type.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class JournalViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    // Pinned so "today" no longer depends on the machine date.
    private val todayJava = java.time.LocalDate.of(2031, 6, 15)
    private val clock = FixedAppClock(kotlin.time.Instant.parse("2031-06-15T12:00:00Z"))
    private val todayForecast = DailyForecast(
        date = todayJava.toKotlinLocalDate(),
        tempLow = 4.0,
        tempHigh = 12.5,
        condition = WeatherCondition.Rainy,
        precipitationMm = 3.2,
        windSpeedKmh = 18.0,
        uvIndex = 2,
        humidity = 80,
    )
    private val tomorrowForecast = todayForecast.copy(
        date = todayJava.plusDays(1).toKotlinLocalDate(),
        tempLow = 20.0,
        tempHigh = 30.0,
        condition = WeatherCondition.Sunny,
    )

    private val logRepository = mockk<LogRepository>(relaxed = true)
    private val outfitRepository = mockk<OutfitRepository>()
    private val reporter = mockk<ShortcutUsageReporter>(relaxed = true)
    private val weatherRepository = mockk<WeatherRepository>()
    private val weatherPrefsRepo = mockk<WeatherPreferencesRepository>()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        every { logRepository.getCalendarDaysForMonth(any()) } returns flowOf(emptyList())
        every { logRepository.getLogsByDate(any()) } returns flowOf(emptyList())
        every { logRepository.getLogPiecesByDate(any()) } returns flowOf(emptyList())
        coEvery {
            logRepository.wearOutfitOnDate(any(), any(), any(), any(), any(), any(), any())
        } returns DataResult.Success(1L)
        every { outfitRepository.getAllOutfitsWithItems() } returns flowOf(emptyList())
        every { weatherPrefsRepo.getWeatherEnabled() } returns flowOf(true)
        every { weatherPrefsRepo.getTemperatureUnit() } returns flowOf(TemperatureUnit.Celsius)
        coEvery { weatherRepository.getForecast() } returns
            DataResult.Success(listOf(todayForecast, tomorrowForecast))
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun buildViewModel(savedState: SavedStateHandle = SavedStateHandle(), clock: AppClock = this.clock) = JournalViewModel(
        shortcutUsageReporter = reporter,
        logRepository = logRepository,
        outfitRepository = outfitRepository,
        imagePathResolver = ImagePathResolver { "/root/$it" },
        weatherRepository = weatherRepository,
        weatherPrefsRepo = weatherPrefsRepo,
        clock = clock,
        savedState = savedState,
    )

    @Test
    fun `todayForecast is the forecast dated today`() = runTest {
        val vm = buildViewModel()
        backgroundScope.launch(testDispatcher) { vm.uiState.collect {} }

        assertEquals(todayForecast, vm.uiState.value.todayForecast)
    }

    @Test
    fun `a journal left open past midnight shows the new day, also in a new month`() = runTest(testDispatcher) {
        val start = Instant.parse("2031-06-30T23:59:30Z")
        val clock = object : AppClock {
            override fun now() = start + testDispatcher.scheduler.currentTime.milliseconds
            override fun timeZone() = TimeZone.UTC
        }
        val lastOfJune = todayForecast.copy(date = LocalDate(2031, 6, 30))
        val firstOfJuly = tomorrowForecast.copy(date = LocalDate(2031, 7, 1))
        coEvery { weatherRepository.getForecast() } returns DataResult.Success(listOf(lastOfJune, firstOfJuly))
        val vm = buildViewModel(clock = clock)
        backgroundScope.launch { vm.uiState.collect {} }
        assertEquals(LocalDate(2031, 6, 30), vm.uiState.value.today)
        assertEquals(lastOfJune, vm.uiState.value.todayForecast)
        assertEquals(listOf(lastOfJune, firstOfJuly), vm.uiState.value.upcomingForecast)

        testScheduler.advanceTimeBy(31.seconds)
        assertEquals(LocalDate(2031, 7, 1), vm.uiState.value.today)
        assertEquals(firstOfJuly, vm.uiState.value.todayForecast)
        assertEquals(listOf(firstOfJuly), vm.uiState.value.upcomingForecast)
        assertEquals(YearMonth(2031, 7), vm.uiState.value.currentYearMonth)
        assertEquals("2031-07-01", vm.uiState.value.selectedDate)
        vm.viewModelScope.cancel()
    }

    @Test
    fun `a day that was picked stays when a new month starts`() = runTest(testDispatcher) {
        val start = Instant.parse("2031-06-30T23:59:30Z")
        val clock = object : AppClock {
            override fun now() = start + testDispatcher.scheduler.currentTime.milliseconds
            override fun timeZone() = TimeZone.UTC
        }
        val vm = buildViewModel(clock = clock)
        backgroundScope.launch { vm.uiState.collect {} }
        vm.selectDate("2031-06-12")
        testScheduler.advanceTimeBy(31.seconds)
        assertEquals(LocalDate(2031, 7, 1), vm.uiState.value.today)
        assertEquals("2031-06-12", vm.uiState.value.selectedDate)
        vm.viewModelScope.cancel()
    }

    @Test
    fun `an outfit logged for last month, in a picker left open past midnight, is shown`() = runTest(testDispatcher) {
        val start = Instant.parse("2031-06-30T23:59:30Z")
        val clock = object : AppClock {
            override fun now() = start + testDispatcher.scheduler.currentTime.milliseconds
            override fun timeZone() = TimeZone.UTC
        }
        val vm = buildViewModel(clock = clock)
        backgroundScope.launch { vm.uiState.collect {} }
        vm.openOutfitPicker()
        testScheduler.advanceTimeBy(31.seconds)
        vm.logOutfitOnDate(outfitId = 7L)
        assertEquals(YearMonth(2031, 6) to "2031-06-30", vm.uiState.value.run { currentYearMonth to selectedDate })
        vm.viewModelScope.cancel()
    }

    @Test
    fun `logOutfitOnDate passes the selected day's forecast weather through`() = runTest {
        val vm = buildViewModel()
        backgroundScope.launch(testDispatcher) { vm.uiState.collect {} }

        vm.selectDate(todayJava.toString())
        vm.openOutfitPicker()
        vm.logOutfitOnDate(outfitId = 7L)

        coVerify {
            logRepository.wearOutfitOnDate(
                outfitId = 7L,
                date = todayJava.toString(),
                temperatureLow = 4.0,
                temperatureHigh = 12.5,
                weatherCondition = WeatherCondition.Rainy,
                precipitationMm = 3.2,
                windSpeedKmh = 18.0,
            )
        }
    }

    @Test
    fun `successful log reports the log_fit shortcut`() = runTest {
        val vm = buildViewModel()
        backgroundScope.launch(testDispatcher) { vm.uiState.collect {} }
        vm.selectDate(todayJava.toString())
        vm.openOutfitPicker()
        vm.logOutfitOnDate(outfitId = 7L)
        verify { reporter.reportUsed("log_fit") }
    }

    @Test
    fun `failed log does not report the shortcut`() = runTest {
        coEvery {
            logRepository.wearOutfitOnDate(any(), any(), any(), any(), any(), any(), any())
        } returns DataResult.Error(RuntimeException("boom"))
        val vm = buildViewModel()
        backgroundScope.launch(testDispatcher) { vm.uiState.collect {} }
        vm.selectDate(todayJava.toString())
        vm.openOutfitPicker()
        vm.logOutfitOnDate(outfitId = 7L)
        verify(exactly = 0) { reporter.reportUsed(any()) }
    }

    @Test
    fun `a change to the journal that fails says so`() = runTest {
        val failed = DataResult.Error(AppError.DatabaseError.QueryError(IllegalStateException("disk full")))
        coEvery { logRepository.setOotd(any(), any()) } returns failed
        coEvery { logRepository.clearOotd(any()) } returns failed
        coEvery { logRepository.deleteLog(any()) } returns failed
        coEvery { logRepository.updateNotesAndCondition(any(), any(), any()) } returns failed
        val vm = buildViewModel()
        val errors = mutableListOf<UiText>()
        backgroundScope.launch(testDispatcher) { vm.actionError.collect { errors += it } }
        backgroundScope.launch(testDispatcher) { vm.uiState.collect {} }
        val day = todayJava.toString()

        vm.toggleOotd(log(3, day))
        assertEquals(1, errors.size)
        vm.toggleOotd(log(3, day, isOotd = 1))
        assertEquals(2, errors.size)
        vm.deleteLog(log(3, day))
        assertEquals(3, errors.size)
        vm.openLogEdit(mockk<OutfitLogWithMeta>(relaxed = true))
        vm.saveLogEdit("Cold feet", null)
        // The sheet stays open and says so itself: it covers the screen's own message.
        assertEquals(3, errors.size)
        assertTrue(vm.uiState.value.editingLog != null && vm.uiState.value.editError != null)
        vm.dismissLogEdit()
        vm.openLogEdit(mockk<OutfitLogWithMeta>(relaxed = true))
        assertEquals(null, vm.uiState.value.editError)
    }

    @Test
    fun `a save that ends after its sheet was closed leaves the next sheet alone`() = runTest {
        val day = todayJava.toString()
        val errors = mutableListOf<UiText>()
        for (answer in listOf(DataResult.Error(AppError.DatabaseError.QueryError(IllegalStateException("disk full"))), DataResult.Success(Unit))) {
            val gate = CompletableDeferred<Unit>()
            coEvery { logRepository.updateNotesAndCondition(1, any(), any()) } coAnswers {
                gate.await()
                answer
            }
            val vm = buildViewModel()
            backgroundScope.launch(testDispatcher) { vm.actionError.collect { errors += it } }
            backgroundScope.launch(testDispatcher) { vm.uiState.collect {} }
            vm.openLogEdit(log(1, day))
            vm.saveLogEdit("Cold feet", null)
            vm.dismissLogEdit()
            vm.openLogEdit(log(2, day))
            gate.complete(Unit)
            assertEquals(2L to null, vm.uiState.value.run { editingLog?.id to editError })
        }
        // The one that failed is still said, by the journal itself.
        assertEquals(1, errors.size)
    }

    @Test
    fun `a change to the journal that works is made once, and says nothing`() = runTest {
        val done = DataResult.Success(Unit)
        coEvery { logRepository.setOotd(any(), any()) } returns done
        coEvery { logRepository.clearOotd(any()) } returns done
        coEvery { logRepository.updateNotesAndCondition(any(), any(), any()) } returns done
        val vm = buildViewModel()
        val errors = mutableListOf<UiText>()
        backgroundScope.launch(testDispatcher) { vm.actionError.collect { errors += it } }
        backgroundScope.launch(testDispatcher) { vm.uiState.collect {} }
        val day = todayJava.toString()
        vm.selectDate(day)

        vm.toggleOotd(log(3, day))
        coVerify(exactly = 1) { logRepository.setOotd(3L, day) }
        coVerify(exactly = 0) { logRepository.clearOotd(any()) }
        vm.toggleOotd(log(3, day, isOotd = 1))
        coVerify(exactly = 1) { logRepository.clearOotd(day) }

        vm.openLogEdit(mockk<OutfitLogWithMeta>(relaxed = true) { every { id } returns 3L })
        assertEquals(3L, vm.uiState.value.editingLog?.id)
        vm.saveLogEdit(" Cold feet ", null)
        coVerify(exactly = 1) { logRepository.updateNotesAndCondition(3L, "Cold feet", null) }
        assertEquals(null, vm.uiState.value.editingLog)
        assertEquals(emptyList(), errors)
    }

    @Test
    fun `logging on a future date does not call the repository`() = runTest {
        val vm = buildViewModel()
        backgroundScope.launch(testDispatcher) { vm.uiState.collect {} }
        vm.selectDate(todayJava.plusDays(1).toString())
        vm.openOutfitPicker()
        vm.logOutfitOnDate(outfitId = 7L)
        coVerify(exactly = 0) {
            logRepository.wearOutfitOnDate(any(), any(), any(), any(), any(), any(), any())
        }
    }

    @Test
    fun `navigateToDate with an invalid date leaves the month unchanged`() = runTest {
        val vm = buildViewModel()
        backgroundScope.launch(testDispatcher) { vm.uiState.collect {} }
        val before = vm.uiState.value.currentYearMonth
        vm.navigateToDate("not-a-date")
        assertEquals(before, vm.uiState.value.currentYearMonth)
    }

    @Test
    fun `navigateToDate with a past date jumps to its month`() = runTest {
        val vm = buildViewModel()
        backgroundScope.launch(testDispatcher) { vm.uiState.collect {} }
        vm.navigateToDate("2024-03-09")
        assertEquals(YearMonth(2024, 3), vm.uiState.value.currentYearMonth)
        assertEquals("2024-03-09", vm.uiState.value.selectedDate)
    }

    private fun log(logId: Long, day: String, isOotd: Int = 0) = mockk<OutfitLogWithMeta>(relaxed = true) {
        every { id } returns logId
        every { date } returns day
        every { this@mockk.isOotd } returns isOotd
    }

    private fun logged(vararg dates: String) = flowOf(dates.map { CalendarDay(it, logCount = 1, hasOotd = 0) })

    @Test
    fun `it opens on today, and a past month on its last day with an outfit`() = runTest {
        every { logRepository.getCalendarDaysForMonth("2031-05") } returns logged("2031-05-02", "2031-05-20")
        val vm = buildViewModel()
        backgroundScope.launch(testDispatcher) { vm.uiState.collect {} }
        assertEquals("2031-06-15", vm.uiState.value.selectedDate)

        vm.previousMonth()
        assertEquals("2031-05-20", vm.uiState.value.selectedDate)
        vm.selectDate("2031-05-03")
        assertEquals("2031-05-03", vm.uiState.value.selectedDate)
        // April has nothing logged, and the day picked in May doesn't stay under it.
        vm.previousMonth()
        assertEquals(null, vm.uiState.value.selectedDate)
        vm.showToday()
        assertEquals("2031-06-15", vm.uiState.value.selectedDate)
    }

    @Test
    fun `a tap while the next month loads never lands on another day`() = runTest {
        val may = MutableSharedFlow<List<CalendarDay>>()
        every { logRepository.getCalendarDaysForMonth("2031-05") } returns may
        coEvery { logRepository.setOotd(any(), any()) } returns DataResult.Success(Unit)
        val vm = buildViewModel()
        backgroundScope.launch(testDispatcher) { vm.uiState.collect {} }
        vm.previousMonth()
        // June is still on screen, and one of its days is tapped.
        assertEquals(YearMonth(2031, 6) to "2031-06-15", vm.uiState.value.run { currentYearMonth to selectedDate })
        vm.selectDate("2031-06-10")
        may.emit(listOf(CalendarDay("2031-05-20", logCount = 1, hasOotd = 0)))
        assertEquals(YearMonth(2031, 5) to "2031-05-20", vm.uiState.value.run { currentYearMonth to selectedDate })

        vm.toggleOotd(log(4, "2031-05-20"))
        coVerify { logRepository.setOotd(4L, "2031-05-20") }
        vm.openOutfitPicker()
        vm.logOutfitOnDate(7L)
        coVerify { logRepository.wearOutfitOnDate(7L, "2031-05-20", any(), any(), any(), any(), any()) }
    }

    @Test
    fun `the day picked is still shown after Android closed the app`() = runTest {
        val savedState = SavedStateHandle()
        buildViewModel(savedState).navigateToDate("2031-03-09")
        val restored = buildViewModel(savedState)
        backgroundScope.launch(testDispatcher) { restored.uiState.collect {} }
        assertEquals(YearMonth(2031, 3) to "2031-03-09", restored.uiState.value.run { currentYearMonth to selectedDate })
    }

    @Test
    fun `deleting a day's only outfit stays on that day`() = runTest {
        val may = MutableStateFlow(listOf("2031-05-02", "2031-05-20").map { CalendarDay(it, logCount = 1, hasOotd = 0) })
        every { logRepository.getCalendarDaysForMonth("2031-05") } returns may
        coEvery { logRepository.deleteLog(9L) } answers {
            may.value = may.value.take(1)
            DataResult.Success(Unit)
        }
        val vm = buildViewModel()
        backgroundScope.launch(testDispatcher) { vm.uiState.collect {} }
        vm.previousMonth()
        vm.deleteLog(log(9, "2031-05-20"))
        assertEquals("2031-05-20", vm.uiState.value.selectedDate)
    }

    @Test
    fun `each outfit has its own pieces`() = runTest {
        val logs = listOf(4L, 5L).map { logId -> mockk<OutfitLogWithMeta>(relaxed = true) { every { id } returns logId } }
        every { logRepository.getLogsByDate("2031-06-15") } returns flowOf(logs)
        val (tee, jeans, dress) = listOf(LogPiece(4, "Tee", null), LogPiece(4, "Jeans", null), LogPiece(5, "Dress", null))
        every { logRepository.getLogPiecesByDate("2031-06-15") } returns flowOf(listOf(tee, jeans, dress))
        val vm = buildViewModel()
        backgroundScope.launch(testDispatcher) { vm.uiState.collect {} }
        assertEquals(listOf(listOf(tee, jeans), listOf(dress)), vm.uiState.value.logs?.map { it.pieces })
    }

    @Test
    fun `nextMonth at the current month stays put`() = runTest {
        val vm = buildViewModel()
        backgroundScope.launch(testDispatcher) { vm.uiState.collect {} }
        val before = vm.uiState.value.currentYearMonth
        vm.nextMonth()
        assertEquals(before, vm.uiState.value.currentYearMonth)
    }

    @Test
    fun `the shortcut opens today's picker once per request`() = runTest {
        val savedState = SavedStateHandle()
        val vm = buildViewModel(savedState)
        backgroundScope.launch(testDispatcher) { vm.uiState.collect {} }
        val request = "entry-1"
        vm.pickOutfitForToday(request)
        assertEquals(todayJava.toString(), vm.uiState.value.pickerDate)
        vm.dismissOutfitPicker()
        vm.pickOutfitForToday(request)
        assertEquals(null, vm.uiState.value.pickerDate)
        vm.pickOutfitForToday("entry-2")
        assertEquals(todayJava.toString(), vm.uiState.value.pickerDate)

        // Android closed the app and brought the screen back.
        val restored = buildViewModel(savedState)
        backgroundScope.launch(testDispatcher) { restored.uiState.collect {} }
        restored.pickOutfitForToday("entry-2")
        assertEquals(null, restored.uiState.value.pickerDate)
    }
}
