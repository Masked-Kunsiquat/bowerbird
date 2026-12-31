package com.closet.features.outfits

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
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
import com.closet.core.data.util.DataResult
import com.closet.core.ui.util.UserMessage
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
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
    fun `a journal left open past midnight shows the new day, on the month it was on`() = runTest(testDispatcher) {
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
        assertEquals(YearMonth(2031, 6), vm.uiState.value.currentYearMonth)
        vm.viewModelScope.cancel()
    }

    @Test
    fun `logOutfitOnDate passes the selected day's forecast weather through`() = runTest {
        val vm = buildViewModel()
        backgroundScope.launch(testDispatcher) { vm.uiState.collect {} }

        vm.selectDate(todayJava.toString())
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
        val errors = mutableListOf<UserMessage>()
        backgroundScope.launch(testDispatcher) { vm.actionError.collect { errors += it } }
        vm.selectDate(todayJava.toString())

        vm.toggleOotd(3L, currentIsOotd = false)
        assertEquals(1, errors.size)
        vm.toggleOotd(3L, currentIsOotd = true)
        assertEquals(2, errors.size)
        vm.deleteLog(3L)
        assertEquals(3, errors.size)
        vm.openLogEdit(mockk<OutfitLogWithMeta>(relaxed = true))
        vm.saveLogEdit("Cold feet", null)
        assertEquals(4, errors.size)
    }

    @Test
    fun `a change to the journal that works is made once, and says nothing`() = runTest {
        val done = DataResult.Success(Unit)
        coEvery { logRepository.setOotd(any(), any()) } returns done
        coEvery { logRepository.clearOotd(any()) } returns done
        coEvery { logRepository.updateNotesAndCondition(any(), any(), any()) } returns done
        val vm = buildViewModel()
        val errors = mutableListOf<UserMessage>()
        backgroundScope.launch(testDispatcher) { vm.actionError.collect { errors += it } }
        backgroundScope.launch(testDispatcher) { vm.uiState.collect {} }
        val day = todayJava.toString()
        vm.selectDate(day)

        vm.toggleOotd(3L, currentIsOotd = false)
        coVerify(exactly = 1) { logRepository.setOotd(3L, day) }
        coVerify(exactly = 0) { logRepository.clearOotd(any()) }
        vm.toggleOotd(3L, currentIsOotd = true)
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
        assertEquals(todayJava.toString() to true, vm.uiState.value.selectedDate to vm.uiState.value.showOutfitPicker)
        vm.selectDate(null)
        vm.pickOutfitForToday(request)
        assertEquals(null to false, vm.uiState.value.selectedDate to vm.uiState.value.showOutfitPicker)
        vm.pickOutfitForToday("entry-2")
        assertEquals(true, vm.uiState.value.showOutfitPicker)

        // Android closed the app and brought the screen back.
        val restored = buildViewModel(savedState)
        backgroundScope.launch(testDispatcher) { restored.uiState.collect {} }
        restored.pickOutfitForToday("entry-2")
        assertEquals(false, restored.uiState.value.showOutfitPicker)
    }
}
