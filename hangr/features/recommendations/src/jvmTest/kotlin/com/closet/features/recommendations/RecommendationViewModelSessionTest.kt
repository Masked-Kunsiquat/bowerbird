package com.closet.features.recommendations

import com.closet.core.data.dao.CandidateItem
import com.closet.core.data.dao.ItemColorHex
import com.closet.core.data.dao.ItemCount
import com.closet.core.data.dao.ItemOccasionName
import com.closet.core.data.dao.ItemPair
import com.closet.core.data.dao.NewOrExistingLog
import com.closet.core.data.model.DailyForecast
import com.closet.core.data.model.TemperatureUnit
import com.closet.core.data.model.WeatherCondition
import com.closet.core.data.repository.ImagePathResolver
import com.closet.core.data.repository.OutfitRepository
import com.closet.core.data.repository.RecommendationRepository
import com.closet.core.data.repository.SuggestionWearer
import com.closet.core.data.repository.WeatherRepository
import com.closet.core.data.time.AppClock
import com.closet.core.data.time.FixedAppClock
import com.closet.features.recommendations.engine.CoWearStats
import com.closet.features.recommendations.engine.ColorHex
import com.closet.features.recommendations.engine.EngineInput
import com.closet.features.recommendations.engine.EngineResult
import com.closet.features.recommendations.engine.OutfitCombo
import com.closet.features.recommendations.engine.OutfitRecommendationEngine
import com.closet.features.recommendations.engine.Requirement
import com.closet.features.recommendations.engine.core
import com.closet.features.recommendations.engine.item as engineItem
import com.closet.features.recommendations.engine.key
import com.closet.features.recommendations.model.RelaxationNote
import com.closet.features.recommendations.model.WeatherConditions
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import shared.base.result.DataResult

@OptIn(ExperimentalCoroutinesApi::class)
class RecommendationViewModelSessionTest {
    @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    // uiState is WhileSubscribed, so a collector must be active for .value to update.
    private val collectorScope = CoroutineScope(UnconfinedTestDispatcher())

    @AfterTest fun tearDown() {
        collectorScope.cancel()
        Dispatchers.resetMain()
    }

    private fun candidate(id: Long, role: String) = CandidateItem(
        id = id,
        name = "Item $id",
        imagePath = null,
        categoryId = null,
        subcategoryId = id,
        outfitRole = role,
        warmthLayer = null,
        washStatus = "Clean",
    )

    // 2 tops x 2 bottoms = exactly 4 valid combos; the engine returns 3 per run.
    private val wearer = mockk<SuggestionWearer>(relaxed = true)
    private val viewModel by lazy { buildViewModel() }

    private fun buildViewModel(
        clock: AppClock = FixedAppClock(Instant.parse("2031-07-10T12:00:00Z")),
        repo: RecommendationRepository = mockk<RecommendationRepository>(),
        engine: OutfitRecommendationEngine = OutfitRecommendationEngine(),
        temperatureUnit: Flow<TemperatureUnit> = flowOf(TemperatureUnit.Fahrenheit),
        weatherRepository: WeatherRepository = mockk(relaxed = true),
        outfitRepository: OutfitRepository = mockk(relaxed = true),
    ): RecommendationViewModel {
        coEvery { repo.getCandidates() } returns DataResult.Success(
            listOf(candidate(1, "Top"), candidate(2, "Top"), candidate(3, "Bottom"), candidate(4, "Bottom")),
        )
        coEvery { repo.getTempPercentiles(any()) } returns DataResult.Success(emptyList())
        coEvery { repo.getRainSuitability(any()) } returns DataResult.Success(emptyList())
        coEvery { repo.getWindSuitability(any()) } returns DataResult.Success(emptyList())
        coEvery { repo.getLastWornDates(any()) } returns DataResult.Success(emptyList())
        coEvery { repo.getItemColorFamilies(any()) } returns DataResult.Success(emptyList())
        coEvery { repo.getItemPatternNames(any()) } returns DataResult.Success(emptyList())
        coEvery { repo.getCoWearPairs(any()) } returns DataResult.Success(emptyList())
        coEvery { repo.getItemLogCounts(any()) } returns DataResult.Success(emptyList())
        coEvery { repo.getTotalLogCount() } returns DataResult.Success(0)
        coEvery { repo.getSavedOutfitPairs(any()) } returns DataResult.Success(emptyList())
        coEvery { repo.getSavedItemCounts(any()) } returns DataResult.Success(emptyList())
        coEvery { repo.getSavedOutfitCount() } returns DataResult.Success(0)
        coEvery { repo.getItemOccasionNames(any()) } returns DataResult.Success(emptyList())
        coEvery { repo.getItemSeasonNames(any()) } returns DataResult.Success(emptyList())
        coEvery { repo.getItemColorHexes(any()) } returns DataResult.Success(emptyList())
        coEvery { repo.getItemEmbeddings(any(), any()) } returns DataResult.Success(emptyMap())
        coEvery { repo.getItemEmbeddings(any()) } returns DataResult.Success(emptyMap())
        coEvery { repo.getSubcategoryCoWearPairs() } returns DataResult.Success(emptyList())
        coEvery { repo.getSubcategorySavedOutfitPairs() } returns DataResult.Success(emptyList())
        coEvery { repo.getSubcategoryLogCounts() } returns DataResult.Success(emptyList())
        coEvery { repo.getSubcategorySavedItemCounts() } returns DataResult.Success(emptyList())
        coEvery { repo.getItemSubcategoryNames(any()) } returns DataResult.Success(emptyMap())
        coEvery { repo.getItemMaterialNames(any()) } returns DataResult.Success(emptyMap())
        coEvery { repo.getMaxLogId() } returns DataResult.Success(0L)
        coEvery { repo.getTrainingItems() } returns DataResult.Success(emptyList())
        coEvery { repo.getTrainingWearLogs() } returns DataResult.Success(emptyList())
        coEvery { repo.getTrainingWearLogItems() } returns DataResult.Success(emptyList())
        return RecommendationViewModel(
            recommendationRepository = repo,
            engine = engine,
            weatherRepository = weatherRepository,
            weatherPrefsRepo = mockk { every { getTemperatureUnit() } returns temperatureUnit },
            outfitRepository = outfitRepository,
            suggestionWearer = wearer,
            lookupRepository = mockk(relaxed = true),
            imagePathResolver = ImagePathResolver { it },
            clock = clock,
            aiPrefsRepo = mockk(relaxed = true) {
                every { getTasteWeightsRaw() } returns flowOf(null)
                every { getTasteWeightsWatermark() } returns flowOf(null)
            },
            computationDispatcher = UnconfinedTestDispatcher(),
        ).also { vm -> collectorScope.launch { vm.uiState.collect { } } }
    }

    private val weather = WeatherConditions(
        tempLowC = 10.0,
        tempHighC = 20.0,
        isRaining = false,
        isWindy = false,
    )

    private fun RecommendationViewModel.ask(weather: WeatherConditions, includeWash: Boolean = false) {
        onFormChange { it.filledIn(weather).copy(includeWash = includeWash) }
        onShowOutfits()
    }

    private fun RecommendationViewModel.askAnything(includeWash: Boolean = false) {
        onFormChange { it.copy(includeWash = includeWash) }
        onShowOutfits()
    }

    private fun results(vm: RecommendationViewModel = viewModel): List<OutfitCombo> {
        val state = vm.uiState.value
        assertIs<RecommendationUiState.Results>(state, "state was $state")
        return state.combos
    }

    private fun keys(combos: List<OutfitCombo>) = combos.map { it.key() }

    @Test fun compatibilitySignalsReachEngineInput() {
        val repo = mockk<RecommendationRepository>()
        val engine = mockk<OutfitRecommendationEngine>()
        val captured = slot<EngineInput>()
        every { engine.recommendDetailed(capture(captured), any(), any(), any(), any()) } returns EngineResult(emptyList(), emptySet())
        val vm = buildViewModel(repo = repo, engine = engine)
        coEvery { repo.getCoWearPairs(any()) } returns DataResult.Success(listOf(ItemPair(1, 3, 4)))
        coEvery { repo.getItemLogCounts(any()) } returns
            DataResult.Success(listOf(ItemCount(1, 4), ItemCount(3, 5)))
        coEvery { repo.getTotalLogCount() } returns DataResult.Success(10)
        coEvery { repo.getSavedOutfitPairs(any()) } returns DataResult.Success(listOf(ItemPair(1, 3, 2)))
        coEvery { repo.getSavedItemCounts(any()) } returns DataResult.Success(listOf(ItemCount(1, 2)))
        coEvery { repo.getSavedOutfitCount() } returns DataResult.Success(4)
        coEvery { repo.getItemOccasionNames(any()) } returns DataResult.Success(
            listOf(
                ItemOccasionName(1, "Formal", 10),
                ItemOccasionName(1, "Casual", 11),
                ItemOccasionName(1, "My Gala", 12),
                ItemOccasionName(2, "My Gala", 12),
            ),
        )
        coEvery { repo.getItemColorHexes(any()) } returns DataResult.Success(
            listOf(
                ItemColorHex(3, "#112233", "#445566", 0.8, "Cool", true),
                ItemColorHex(3, "#778899", null, null, "Warm", false),
            ),
        )
        val v1 = floatArrayOf(1.0f, 0.0f, 0.0f)
        val v2 = floatArrayOf(0.9f, 0.43588989f, 0.0f)
        coEvery { repo.getItemEmbeddings(any()) } returns DataResult.Success(mapOf(1L to v1, 2L to v2))
        coEvery { repo.getSubcategoryCoWearPairs() } returns DataResult.Success(listOf(ItemPair(10, 20, 3)))
        coEvery { repo.getSubcategorySavedOutfitPairs() } returns DataResult.Success(listOf(ItemPair(10, 20, 2)))
        coEvery { repo.getSubcategoryLogCounts() } returns DataResult.Success(listOf(ItemCount(10, 3)))
        coEvery { repo.getSubcategorySavedItemCounts() } returns DataResult.Success(listOf(ItemCount(10, 2)))
        coEvery { repo.getItemSubcategoryNames(any()) } returns DataResult.Success(
            mapOf(1L to "Sweater", 3L to "Jeans"),
        )
        coEvery { repo.getItemMaterialNames(any()) } returns DataResult.Success(
            mapOf(1L to setOf("Wool", "Cashmere"), 3L to setOf("Denim")),
        )

        vm.ask(weather)

        val input = captured.captured
        assertEquals(
            CoWearStats(
                pairCounts = mapOf((1L to 3L) to 5.0),
                itemCounts = mapOf(1L to 5.0, 3L to 5.0),
                total = 12.0,
            ),
            input.coWear,
        )
        val items = input.candidates.associateBy { it.id }
        assertEquals(3.5, items.getValue(1).formalityLevel)
        assertEquals(null, items.getValue(2).formalityLevel)
        // The measured hex leads, with the name hex kept as its fallback.
        assertEquals(
            listOf(
                ColorHex("#445566", "Cool", share = 0.8, wearsAsNeutral = true, fallbackHex = "#112233"),
                ColorHex("#778899", "Warm", share = null, wearsAsNeutral = false, fallbackHex = "#778899"),
            ),
            items.getValue(3).colorHexes,
        )
        assertEquals(emptyList(), items.getValue(1).colorHexes)
        assertEquals("Sweater", items.getValue(1).subcategoryName)
        assertEquals(null, items.getValue(2).subcategoryName)
        assertEquals("Jeans", items.getValue(3).subcategoryName)
        assertEquals(setOf("Wool", "Cashmere"), items.getValue(1).materials)
        assertEquals(emptySet(), items.getValue(2).materials)
        assertEquals(setOf("Denim"), items.getValue(3).materials)
        assertEquals(1, input.itemNeighbors[1L]?.size)
        assertEquals(2L, input.itemNeighbors[1L]?.first()?.itemId)
        assertEquals(
            CoWearStats(
                pairCounts = mapOf((10L to 20L) to 4.0),
                itemCounts = mapOf(10L to 4.0),
                total = 12.0,
            ),
            input.subcategoryCoWear,
        )
    }

    @Test fun calendarSeasonComesFromTheClockMonth() {
        fun seasonFor(instant: String): String? {
            val engine = mockk<OutfitRecommendationEngine>()
            val captured = slot<EngineInput>()
            every { engine.recommendDetailed(capture(captured), any(), any(), any(), any()) } returns EngineResult(emptyList(), emptySet())
            buildViewModel(
                clock = FixedAppClock(Instant.parse(instant)),
                repo = mockk<RecommendationRepository>(),
                engine = engine,
            ).ask(weather)
            return captured.captured.calendarSeason
        }
        assertEquals("Winter", seasonFor("2031-01-10T12:00:00Z"))
        assertEquals("Summer", seasonFor("2031-07-10T12:00:00Z"))
    }

    @Test fun regenerateShowsUnseenComboThenCycles() {
        viewModel.ask(weather)
        val first = results()
        assertEquals(3, first.size)

        viewModel.onShowOthers()
        val second = results()
        // Show others is unseeded: assert the property, not an order. Only the 4th combo is unseen.
        assertEquals(1, second.size)
        assertNotEquals(keys(first).toSet(), keys(second).toSet())
        assertTrue(keys(second).none { it in keys(first) })

        // Every combo has now been shown; the cycle restarts instead of NoResults.
        viewModel.onShowOthers()
        assertTrue(results().isNotEmpty())
    }

    /**
     * Echo-chamber guard (Review Focus 3) on 3 tops (1-3) x 3 bottoms (4-6). Of 40 logs, Top 1 +
     * Bottom 4 were worn together 20 times; Top 2 and Bottom 5 were each worn 6 times, never with
     * each other or with 1 or 4. (The date seed alone leads with 2 + 5.)
     */
    private fun echoChamberViewModel(withHistory: Boolean): RecommendationViewModel {
        val repo = mockk<RecommendationRepository>()
        val vm = buildViewModel(repo = repo)
        coEvery { repo.getCandidates() } returns DataResult.Success(
            listOf(1L, 2L, 3L).map { candidate(it, "Top") } + listOf(4L, 5L, 6L).map { candidate(it, "Bottom") },
        )
        if (withHistory) {
            coEvery { repo.getCoWearPairs(any()) } returns DataResult.Success(listOf(ItemPair(1, 4, 20)))
            coEvery { repo.getItemLogCounts(any()) } returns DataResult.Success(
                listOf(ItemCount(1, 20), ItemCount(2, 6), ItemCount(4, 20), ItemCount(5, 6)),
            )
            coEvery { repo.getTotalLogCount() } returns DataResult.Success(40)
        }
        return vm
    }

    @Test fun dominantCoWornPairDoesNotCrowdOutOtherCores() {
        val dominant = setOf(1L, 4L)
        fun usesNeither(combo: OutfitCombo) = combo.core().none { it in dominant }

        // Habit: the same date seed without history leads with a different core.
        val cold = echoChamberViewModel(withHistory = false)
        cold.ask(weather)
        assertNotEquals(dominant, results(cold).first().core(), "without history the seed leads elsewhere")

        val vm = echoChamberViewModel(withHistory = true)
        vm.ask(weather)
        val first = results(vm)
        assertEquals(dominant, first.first().core(), "habit ranks the dominant pair first")
        assertEquals(3, first.map { it.core() }.toSet().size, "the page has three distinct cores")
        assertTrue(first.any(::usesNeither), "the first page has a core with neither dominant item")

        vm.onShowOthers()
        val second = results(vm)
        assertTrue(second.isNotEmpty())
        assertTrue(second.none { it.core() == dominant }, "Show others does not repeat the dominant pair")
        assertTrue(second.any(::usesNeither), "Show others surfaces a core with neither dominant item")
        assertTrue(keys(second).none { it in keys(first) }, "Show others shows only unseen combos")
    }

    @Test fun freshSessionRepeatsTheFirstRun() {
        viewModel.ask(weather)
        val first = keys(results())
        viewModel.onShowOthers()
        viewModel.ask(weather)
        assertEquals(first, keys(results()))
    }

    /** A mocked engine that returns [pool] from every recommend and records each call's page size and shownPage. */
    private fun recordingEngine(
        pool: List<OutfitCombo>,
        calls: MutableList<Pair<Int, Boolean>>,
    ): OutfitRecommendationEngine = mockk {
        every { recommendDetailed(any(), any(), any(), any(), any()) } answers {
            calls += secondArg<Int>() to arg<Boolean>(4)
            EngineResult(pool, emptySet())
        }
        every { itemScore(any(), any()) } returns 1.0
    }

    @Test fun `the engine is asked for the page it shows`() {
        val calls = mutableListOf<Pair<Int, Boolean>>()
        buildViewModel(engine = recordingEngine(emptyList(), calls)).ask(weather)
        assertEquals(listOf(OutfitRecommendationEngine.TOP_N to true), calls)
    }

    @Test fun `the page that asks waits for the unit from Settings`() {
        val unit = MutableSharedFlow<TemperatureUnit>()
        val vm = buildViewModel(temperatureUnit = unit)
        assertEquals(RecommendationUiState.Loading, vm.uiState.value)
        collectorScope.launch { unit.emit(TemperatureUnit.Fahrenheit) }
        assertEquals(RecommendationUiState.Asking, vm.uiState.value)
        assertEquals(TemperatureUnit.Fahrenheit, vm.form.unit)
    }

    private val yesterday =
        DailyForecast(LocalDate(2031, 7, 9), 30.0, 38.0, WeatherCondition.Sunny, precipitationMm = 0.0, windSpeedKmh = 5.0, uvIndex = null, humidity = null)
    private val cool = yesterday.copy(date = LocalDate(2031, 7, 10), tempLow = 4.0, tempHigh = 9.0)

    @Test fun `the weather is filled in from today, not from the first day of an older forecast`() {
        val vm = buildViewModel(
            clock = FixedAppClock(Instant.parse("2031-07-10T00:30:00Z")),
            weatherRepository = mockk { coEvery { getForecast() } returns DataResult.Success(listOf(yesterday, cool)) },
        )
        assertEquals(4.0, vm.form.weather()?.tempLowC)
    }

    @Test fun `a late forecast leaves typed weather alone, and a picked occasion doesn't stop it`() {
        val forecast = CompletableDeferred<DataResult<List<DailyForecast>>>()
        val repository = mockk<WeatherRepository> { coEvery { getForecast() } coAnswers { forecast.await() } }
        val typed = buildViewModel(weatherRepository = repository)
        val picked = buildViewModel(weatherRepository = repository)
        typed.onFormChange { it.copy(low = "60") }
        picked.onFormChange { it.copy(occasionId = 2) }
        forecast.complete(DataResult.Success(listOf(cool)))
        assertEquals("60" to "", typed.form.low to typed.form.high)
        assertEquals(2L to 4.0, picked.form.occasionId to picked.form.weather()?.tempLowC)
    }

    @Test fun `change goes back to the page as it was filled in`() {
        viewModel.ask(weather, includeWash = true)
        val asked = viewModel.form
        viewModel.onChange()
        assertEquals(RecommendationUiState.Asking, viewModel.uiState.value)
        assertEquals(asked, viewModel.form)
    }

    @Test fun `asking for others right after change isn't taken back by the page that asks`() {
        var wait: CompletableDeferred<Unit>? = null
        val vm = buildViewModel(
            temperatureUnit = flow {
                wait?.await()
                emit(TemperatureUnit.Fahrenheit)
            },
        )
        vm.askAnything()
        val settings = CompletableDeferred<Unit>()
        wait = settings
        vm.onChange()
        wait = null
        vm.onShowOthers()
        settings.complete(Unit)
        assertIs<RecommendationUiState.Results>(vm.uiState.value)
    }

    @Test fun `a second tap on save doesn't save the outfit twice`() {
        val outfits = mockk<OutfitRepository> { coEvery { createOutfit(any(), any(), any()) } returns DataResult.Success(1) }
        val vm = buildViewModel(outfitRepository = outfits)
        vm.askAnything()
        val combo = results(vm).first()
        vm.onSave(combo)
        vm.onSave(combo)
        coVerify(exactly = 1) { outfits.createOutfit(any(), any(), any()) }
    }

    // Learned taste is paused (#142): stored weights are ignored and nothing is trained,
    // whether the stored watermark matches or is stale.
    @Test fun pausedLearnedTasteIgnoresCachedWeights() = assertPausedTaste(watermark = "v5:25:42")

    @Test fun pausedLearnedTasteNeverTrainsOnAStaleWatermark() = assertPausedTaste(watermark = "v4:3:7")

    private fun assertPausedTaste(watermark: String) {
        val repo = mockk<RecommendationRepository>()
        val customWeights = com.closet.features.recommendations.engine.learning.TasteWeights(historyLift = 1.8)
        val prefs = mockk<com.closet.core.data.repository.AiPreferencesRepository>(relaxed = true) {
            every { getTasteWeightsWatermark() } returns flowOf(watermark)
            every { getTasteWeightsRaw() } returns flowOf(customWeights.serialize())
        }
        val inputs = mutableListOf<EngineInput>()
        val vm = buildViewModel(repo = repo).let {
            coEvery { repo.getTotalLogCount() } returns DataResult.Success(25)
            coEvery { repo.getMaxLogId() } returns DataResult.Success(42L)
            RecommendationViewModel(
                recommendationRepository = repo,
                engine = washEngine(EngineResult(onePage, emptySet()), inputs),
                weatherRepository = mockk(relaxed = true),
                weatherPrefsRepo = mockk { every { getTemperatureUnit() } returns flowOf(TemperatureUnit.Fahrenheit) },
                outfitRepository = mockk(relaxed = true),
                suggestionWearer = mockk(relaxed = true),
                lookupRepository = mockk(relaxed = true),
                imagePathResolver = ImagePathResolver { it },
                clock = FixedAppClock(Instant.parse("2031-07-10T12:00:00Z")),
                aiPrefsRepo = prefs,
                computationDispatcher = UnconfinedTestDispatcher(),
            ).also { v -> collectorScope.launch { v.uiState.collect { } } }
        }
        vm.ask(weather)
        assertEquals(
            com.closet.features.recommendations.engine.learning.TasteWeights.DEFAULT,
            inputs.first().tasteWeights,
        )
        coVerify(exactly = 0) { repo.getTrainingWearLogs() }
        coVerify(exactly = 0) { prefs.setTasteWeights(any(), any()) }
    }

    // ── PR 3 of #147: the wash choice and the relaxation notes ────────────────

    /** A mocked engine that returns [result] from every run and records each run's input. */
    private fun washEngine(result: EngineResult, inputs: MutableList<EngineInput>): OutfitRecommendationEngine = mockk {
        every { recommendDetailed(any(), any(), any(), any(), any()) } answers {
            inputs += firstArg<EngineInput>()
            result
        }
        every { itemScore(any(), any()) } returns 1.0
    }

    private val onePage = listOf(
        OutfitCombo(listOf(engineItem(1, "Top"), engineItem(3, "Bottom")), 1.0),
        OutfitCombo(listOf(engineItem(2, "Top"), engineItem(4, "Bottom")), 0.9),
    )

    @Test fun `the wash choice reaches the pipeline`() {
        val inputs = mutableListOf<EngineInput>()
        val vm = buildViewModel(engine = washEngine(EngineResult(onePage, emptySet()), inputs))
        vm.ask(weather, includeWash = true)
        assertTrue(inputs.isNotEmpty() && inputs.all { it.includeWash }, "inputs ${inputs.map { it.includeWash }}")
        assertEquals(true, (vm.uiState.value as RecommendationUiState.Results).includeWash)
    }

    @Test fun `regenerate keeps the wash choice`() {
        val inputs = mutableListOf<EngineInput>()
        val vm = buildViewModel(engine = washEngine(EngineResult(onePage, emptySet()), inputs))
        vm.ask(weather, includeWash = true)
        inputs.clear()
        vm.onShowOthers()
        assertTrue(inputs.isNotEmpty() && inputs.all { it.includeWash }, "inputs ${inputs.map { it.includeWash }}")
    }

    @Test fun `skipping the weather keeps the wash choice`() {
        val inputs = mutableListOf<EngineInput>()
        val vm = buildViewModel(engine = washEngine(EngineResult(onePage, emptySet()), inputs))
        vm.askAnything(includeWash = true)
        assertTrue(inputs.isNotEmpty() && inputs.all { it.includeWash }, "inputs ${inputs.map { it.includeWash }}")
    }

    @Test fun `results carry the run's notes`() {
        val result = EngineResult(onePage, setOf(Requirement.RAIN), washWouldKeep = setOf(Requirement.RAIN))
        val vm = buildViewModel(engine = washEngine(result, mutableListOf()))
        vm.ask(weather)
        val state = assertIs<RecommendationUiState.Results>(vm.uiState.value)
        assertEquals(listOf(RelaxationNote(Requirement.RAIN, inWash = true)), state.notes)
    }

    @Test fun `wear today logs the combo's pieces`() {
        coEvery { wearer.wear(any(), any()) } returns DataResult.Success(NewOrExistingLog(5, isNew = true))
        viewModel.askAnything()
        val combo = results().first()
        viewModel.onWearToday(combo)
        coVerify(exactly = 1) { wearer.wear(match { it.toSet() == combo.key() }, any()) }
        assertEquals(setOf(combo.key()), viewModel.wears.worn.value.keys)
    }
}
