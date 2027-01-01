package com.closet.features.recommendations

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.closet.core.data.dao.CandidateItem
import com.closet.core.data.model.OccasionEntity
import com.closet.core.data.repository.AiPreferencesRepository
import com.closet.core.data.repository.ImagePathResolver
import com.closet.core.data.repository.LookupRepository
import com.closet.core.data.repository.OutfitRepository
import com.closet.core.data.repository.RecommendationRepository
import com.closet.core.data.repository.SuggestionWearer
import com.closet.core.data.repository.SuggestionWears
import com.closet.core.data.repository.WeatherPreferencesRepository
import com.closet.core.data.repository.WeatherRepository
import com.closet.core.data.time.AppClock
import com.closet.features.recommendations.engine.EngineInput
import com.closet.features.recommendations.engine.EngineItem
import com.closet.features.recommendations.engine.EngineResult
import com.closet.features.recommendations.engine.EngineWeather
import com.closet.features.recommendations.engine.OutfitCombo
import com.closet.features.recommendations.engine.OutfitRecommendationEngine
import com.closet.features.recommendations.engine.buildItemNeighbors
import com.closet.features.recommendations.engine.formalityLevel
import com.closet.features.recommendations.engine.key
import com.closet.features.recommendations.engine.learning.ConditionalLogitOptimizer
import com.closet.features.recommendations.engine.learning.HistoricalWearLog
import com.closet.features.recommendations.engine.learning.TasteWeightTrainer
import com.closet.features.recommendations.engine.learning.TasteWeights
import com.closet.features.recommendations.engine.withEffectiveWeather
import com.closet.features.recommendations.model.RelaxationNote
import com.closet.features.recommendations.model.WeatherConditions
import com.closet.features.recommendations.model.outfitReasons
import com.closet.features.recommendations.model.relaxationNotes
import com.closet.features.recommendations.model.toConditions
import kotlin.random.Random
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import shared.base.result.DataResult

private val logger = Logger.withTag("RecommendationViewModel")

/**
 * ViewModel for the outfit recommendations flow.
 *
 * ### State machine
 * [RecommendationUiState.Asking] → [RecommendationUiState.Loading] → [RecommendationUiState.Results],
 * [RecommendationUiState.NoResults] or [RecommendationUiState.Error]. "Show others" loads again with
 * what was asked, and "Change" goes back to asking, with [form] as it was.
 *
 * ### Engine invocation
 * All four score queries run in parallel via [async]/[coroutineScope]. The results
 * are mapped to [EngineInput] and handed off to [OutfitRecommendationEngine] — a pure
 * class that performs no I/O.
 *
 * ### One-shot events
 * - [wears]: what "Wear today" did, for a message with Undo.
 * - [saveResult]: emits a [SaveResult] when "Save" completes or fails.
 */
class RecommendationViewModel(
    private val recommendationRepository: RecommendationRepository,
    private val engine: OutfitRecommendationEngine,
    private val weatherRepository: WeatherRepository,
    private val weatherPrefsRepo: WeatherPreferencesRepository,
    private val outfitRepository: OutfitRepository,
    suggestionWearer: SuggestionWearer,
    private val lookupRepository: LookupRepository,
    private val imagePathResolver: ImagePathResolver,
    private val aiPrefsRepo: AiPreferencesRepository,
    private val clock: AppClock,
    private val computationDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    /** Candidates → score queries → EngineInput → engine; taste weights come from [resolveTasteWeights]. */
    private val pipeline = RecommendationPipeline(
        recommendationRepository = recommendationRepository,
        engine = engine,
        computationDispatcher = computationDispatcher,
        tasteWeights = { totalLogCount -> resolveTasteWeights(totalLogCount) },
    )

    // -------------------------------------------------------------------------
    // Occasions list
    // -------------------------------------------------------------------------

    /**
     * Full list of occasions from the lookup table.
     * The chips of the page that asks.
     */
    val occasions: StateFlow<List<OccasionEntity>> = lookupRepository.getOccasions()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    // -------------------------------------------------------------------------
    // UI state
    // -------------------------------------------------------------------------

    private val _uiState = MutableStateFlow<RecommendationUiState>(RecommendationUiState.Loading)
    val uiState: StateFlow<RecommendationUiState> = _uiState.asStateFlow()

    /** What is filled in. Compose state, not a flow: a text field fed by a flow can lose letters. */
    var form by mutableStateOf(SuggestionForm())
        private set

    /** Once the weather was changed by hand, the forecast no longer fills it in. */
    private var weatherTouched = false

    /**
     * Keys of the outfits shown in the current suggestion session. Show others excludes them
     * so it shows unseen outfits; cleared when a new session starts ("Show outfits")
     * and reset when every outfit has been shown (the cycle restarts).
     */
    private val shownComboKeys = mutableSetOf<Set<Long>>()

    /** Keys of the page shown last; the cycle restart excludes them so it doesn't repeat that page. */
    private var lastPageKeys: Set<Set<Long>> = emptySet()

    private var runJob: Job? = null

    // -------------------------------------------------------------------------
    // One-shot events
    // -------------------------------------------------------------------------

    /** "Wear today" on the combos, by their [key]. */
    val wears = SuggestionWears(suggestionWearer, clock, viewModelScope)

    /**
     * Emits a [SaveResult] when "Save" completes or fails.
     * The UI collects this to show a confirmation snackbar or an error message.
     */
    // A channel keeps the result while the screen is being turned.
    private val _saveResult = Channel<SaveResult>(Channel.UNLIMITED)
    val saveResult: Flow<SaveResult> = _saveResult.receiveAsFlow()

    // -------------------------------------------------------------------------
    // Event handlers
    // -------------------------------------------------------------------------

    init {
        ask()
    }

    /** Takes the change, not the changed form: a tap can come before the page shows a forecast that just arrived. */
    fun onFormChange(change: (SuggestionForm) -> SuggestionForm) {
        val changed = change(form)
        if (!changed.sameWeather(form)) weatherTouched = true
        form = changed
    }

    /** "Show outfits", and "Try again" after an error: a new session with what is filled in. */
    fun onShowOutfits() =
        runEngine(occasionId = form.occasionId, weather = form.weather(), includeWash = form.includeWash, firstOfSession = true)

    /** "Show others": outfits not shown yet, for what was asked. */
    fun onShowOthers() {
        val shown = _uiState.value as? RecommendationUiState.Results ?: return
        runEngine(shown.occasionId, shown.weather, shown.includeWash, firstOfSession = false)
    }

    /** "Change": back to the page that asks, filled in as it was. */
    fun onChange() {
        runJob?.cancel()
        ask()
    }

    /** "Wear today": puts the combo in today's journal, and only there. */
    fun onWearToday(combo: OutfitCombo) = wears.wear(combo.key())

    private val _saved = MutableStateFlow<Set<Set<Long>>>(emptySet())

    /** The outfits saved from here, or being saved, by their [key]: a second tap must not save another one. */
    val saved: StateFlow<Set<Set<Long>>> = _saved.asStateFlow()

    /** "Save outfit": keeps the combo in Outfits, without a name, and logs nothing. */
    fun onSave(combo: OutfitCombo) {
        val key = combo.key()
        if (key in _saved.value) return
        _saved.update { it + setOf(key) }
        viewModelScope.launch {
            when (val result = outfitRepository.createOutfit(name = null, notes = null, itemIds = combo.items.map { it.id })) {
                is DataResult.Success -> _saveResult.send(SaveResult.Saved)

                is DataResult.Error -> {
                    logger.e("RecommendationViewModel: failed to save outfit", result.throwable)
                    _saved.update { it - setOf(key) }
                    _saveResult.send(SaveResult.Failed)
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Internal helpers
    // -------------------------------------------------------------------------

    private var askJob: Job? = null

    /** Shows the page that asks once the unit is known, then fills in today's forecast, which can take a while. */
    private fun ask() {
        askJob?.cancel()
        askJob = viewModelScope.launch {
            form = form.copy(unit = weatherPrefsRepo.getTemperatureUnit().first())
            _uiState.value = RecommendationUiState.Asking
            if (weatherTouched) return@launch
            val days = (weatherRepository.getForecast() as? DataResult.Success)?.data ?: return@launch
            // By date: a forecast fetched before midnight still starts with yesterday.
            val today = days.find { it.date == clock.today() } ?: return@launch
            if (!weatherTouched && _uiState.value == RecommendationUiState.Asking) form = form.filledIn(today.toConditions())
        }
    }

    /**
     * Runs the full engine pipeline:
     * 1. Transitions to [Loading].
     * 2. Calls [RecommendationRepository.getCandidates] for the candidate pool.
     * 3. Executes the four score queries in parallel.
     * 4. Maps results to [EngineInput] (including [CandidateItem] → [EngineItem]).
     * 5. Calls [OutfitRecommendationEngine.recommend], excluding every combo shown so far this
     *    session ([shownComboKeys]; cleared when [firstOfSession]).
     * 6. Wrap-around: if exclusion leaves nothing, retries excluding only the last page
     *    ([lastPageKeys]), then with no exclusion, and resets the session set — the cycle
     *    restarts instead of showing "no results".
     * 7. Records the page's keys in [shownComboKeys] and transitions to [Results], [NoResults] or [Error].
     */
    private fun runEngine(
        occasionId: Long?,
        weather: WeatherConditions?,
        includeWash: Boolean,
        firstOfSession: Boolean,
    ) {
        runJob?.cancel()
        askJob?.cancel()
        if (firstOfSession) { // new suggestion session
            shownComboKeys.clear()
            lastPageKeys = emptySet()
        }
        _uiState.value = RecommendationUiState.Loading
        runJob = viewModelScope.launch {
            try {
                val outcome = fetchAndRun(occasionId, weather, includeWash, firstOfSession)
                val combos = outcome.combos
                lastPageKeys = combos.map { it.key() }.toSet()
                shownComboKeys.addAll(lastPageKeys)
                _uiState.value = if (combos.isEmpty()) {
                    RecommendationUiState.NoResults
                } else {
                    RecommendationUiState.Results(
                        combos = combos,
                        occasionId = occasionId,
                        weather = weather,
                        notes = outcome.notes,
                        includeWash = includeWash,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.e("RecommendationViewModel: engine pipeline failed", e)
                _uiState.value = RecommendationUiState.Error(e.message)
            }
        }
    }

    /**
     * Data fetch + engine for one run; returns the [OutfitCombo]s to show and the run's
     * relaxation notes. Every engine run in one call (including the wrap-around retries) uses
     * the same kept requirements, so the last result's notes describe the page.
     *
     * [pipeline] builds the [EngineInput] once (candidates, parallel score queries, taste
     * weights); this function owns the session parts: the exclusion wrap-around and the
     * jitter choice.
     *
     * @throws IllegalStateException if any repository call returns [DataResult.Error].
     */
    private suspend fun fetchAndRun(
        occasionId: Long?,
        weather: WeatherConditions?,
        includeWash: Boolean,
        firstOfSession: Boolean,
    ): RunOutcome {
        val today = clock.today()

        // 1–6. Candidates → parallel queries → EngineInput (see RecommendationPipeline).
        val baseRequest = PipelineRequest(
            today = today,
            occasionId = occasionId,
            weather = weather,
            topN = OutfitRecommendationEngine.TOP_N,
            jitter = Random(today.toEpochDays()),
            includeWash = includeWash,
        )
        val input = pipeline.engineInput(baseRequest) ?: return RunOutcome(emptyList(), emptyList())

        // 6. Run the pure engine. Show others excludes combos already shown
        //    this session. Only the session's first run seeds the engine's selection with the
        //    date (the day's first pick is stable within a day but varies between days);
        //    Show others uses an unseeded Random.
        var lastResult: EngineResult? = null
        val runEngineOnce = { exclude: Set<Set<Long>> ->
            // First pick of a session is seeded by the date; Show others is unseeded.
            val jitter = if (firstOfSession) Random(today.toEpochDays()) else Random(Random.nextLong())
            pipeline.recommend(
                input,
                baseRequest.copy(exclude = exclude, jitter = jitter, shownPage = true),
            ).also { lastResult = it }.combos
        }
        val shownSoFar = shownComboKeys.toSet()
        var combos = runEngineOnce(shownSoFar)
        if (combos.isEmpty() && shownSoFar.isNotEmpty()) {
            // Everything has been shown: restart the cycle, avoiding the page just seen if
            // possible. runEngine then records only the new page's keys.
            shownComboKeys.clear()
            if (lastPageKeys.isNotEmpty() && lastPageKeys != shownSoFar) {
                combos = runEngineOnce(lastPageKeys)
            }
            if (combos.isEmpty()) combos = runEngineOnce(emptySet())
        }
        if (combos.isEmpty()) return RunOutcome(emptyList(), emptyList())
        val notes = lastResult?.let { relaxationNotes(it, input.occasion) }.orEmpty()

        val unit = weatherPrefsRepo.getTemperatureUnit().first()
        val explained = withContext(computationDispatcher) {
            combos.map { it.copy(reasons = outfitReasons(it.items, input, engine, unit)) }
        }
        return RunOutcome(explained, notes)
    }

    /** What one run shows: the page and its relaxation notes. */
    private data class RunOutcome(val combos: List<OutfitCombo>, val notes: List<RelaxationNote>)

    /**
     * Resolves the user's personalized [TasteWeights] from [AiPreferencesRepository], retraining
     * on [computationDispatcher] when `totalLogCount >= 20` and the database log watermark
     * (`"$TASTE_WEIGHTS_SCHEMA_VERSION:$totalLogCount:$maxLogId"`) differs from the stored watermark.
     *
     * Any failure during training logs a warning and falls back to the stored or [TasteWeights.DEFAULT]
     * weights so recommendation generation is never blocked.
     *
     * While [LEARNED_TASTE_ENABLED] is false, this always returns [TasteWeights.DEFAULT] and never
     * trains or reads stored weights.
     */
    private suspend fun resolveTasteWeights(totalLogCount: Int): TasteWeights {
        if (!LEARNED_TASTE_ENABLED || totalLogCount < ConditionalLogitOptimizer.MIN_STRATA_FOR_TRAINING) {
            return TasteWeights.DEFAULT
        }
        return try {
            val maxLogId = (recommendationRepository.getMaxLogId() as? DataResult.Success)?.data ?: 0L
            val currentWatermark = "$TASTE_WEIGHTS_SCHEMA_VERSION:$totalLogCount:$maxLogId"
            val storedWatermark = aiPrefsRepo.getTasteWeightsWatermark().first()
            val storedRaw = aiPrefsRepo.getTasteWeightsRaw().first()

            if (storedWatermark == currentWatermark && !storedRaw.isNullOrBlank()) {
                return TasteWeights.deserialize(storedRaw)
            }

            val trained = trainTasteWeightsFromRepo()
            val persistResult = aiPrefsRepo.setTasteWeights(trained.serialize(), currentWatermark)
            if (persistResult is DataResult.Error) {
                logger.w("RecommendationViewModel: failed to persist taste weights — using in-memory weights", persistResult.throwable)
            }
            trained
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.w("RecommendationViewModel: taste weight resolution failed — falling back to DEFAULT", e)
            TasteWeights.DEFAULT
        }
    }

    private suspend fun trainTasteWeightsFromRepo(): TasteWeights = coroutineScope {
        val trainingItemsDeferred = async {
            recommendationRepository.getTrainingItems().unwrapOrThrow("getTrainingItems")
        }
        val wearLogsDeferred = async {
            recommendationRepository.getTrainingWearLogs().unwrapOrThrow("getTrainingWearLogs")
        }
        val wearLogItemsDeferred = async {
            recommendationRepository.getTrainingWearLogItems().unwrapOrThrow("getTrainingWearLogItems")
        }

        val trainingItems = trainingItemsDeferred.await()
        val wearLogs = wearLogsDeferred.await()
        val wearLogItems = wearLogItemsDeferred.await()
        if (trainingItems.isEmpty() || wearLogs.size < ConditionalLogitOptimizer.MIN_STRATA_FOR_TRAINING) {
            return@coroutineScope TasteWeights.DEFAULT
        }

        val allItemIds = trainingItems.map { it.id }
        val colorFamiliesDeferred = async {
            recommendationRepository.getItemColorFamilies(allItemIds).unwrapOrThrow("getItemColorFamilies")
        }
        val patternNamesDeferred = async {
            recommendationRepository.getItemPatternNames(allItemIds).unwrapOrThrow("getItemPatternNames")
        }
        val occasionNamesDeferred = async {
            recommendationRepository.getItemOccasionNames(allItemIds).unwrapOrThrow("getItemOccasionNames")
        }
        val colorHexesDeferred = async {
            recommendationRepository.getItemColorHexes(allItemIds).unwrapOrThrow("getItemColorHexes")
        }
        val embeddingsDeferred = async {
            recommendationRepository.getItemEmbeddings(allItemIds).unwrapOrThrow("getItemEmbeddings")
        }
        val subcategoryNamesDeferred = async {
            recommendationRepository.getItemSubcategoryNames(allItemIds).unwrapOrThrow("getItemSubcategoryNames")
        }
        val materialNamesDeferred = async {
            recommendationRepository.getItemMaterialNames(allItemIds).unwrapOrThrow("getItemMaterialNames")
        }
        val tempPercentilesDeferred = async {
            recommendationRepository.getTempPercentiles(allItemIds).unwrapOrThrow("getTempPercentiles")
        }
        val rainDeferred = async {
            recommendationRepository.getRainSuitability(allItemIds).unwrapOrThrow("getRainSuitability")
        }

        val colorFamilyMap = colorFamiliesDeferred.await()
            .groupBy { it.clothingItemId }
            .mapValues { (_, rows) -> rows.map { it.colorFamily }.toSet() }
        val patternNamesMap = patternNamesDeferred.await()
            .groupBy { it.clothingItemId }
            .mapValues { (_, rows) -> rows.map { it.patternName } }
        val occasionNamesMap = occasionNamesDeferred.await()
            .groupBy({ it.clothingItemId }, { it.occasionName })
        val colorHexesMap = colorHexesDeferred.await()
            .groupBy({ it.clothingItemId }, { it.toColorHex() })
        val embeddingsMap = embeddingsDeferred.await()
        val subcategoryNamesMap = subcategoryNamesDeferred.await()
        val materialNamesMap = materialNamesDeferred.await()
        val tempMap = tempPercentilesDeferred.await().associateBy { it.clothingItemId }
        val rainMap = rainDeferred.await().associateBy { it.clothingItemId }

        withContext(computationDispatcher) {
            val createdDates = HashMap<Long, LocalDate>(trainingItems.size)
            val engineItems = trainingItems.map { row ->
                val patterns = patternNamesMap[row.id] ?: emptyList()
                row.createdAtEpochMillis?.let { millis ->
                    runCatching {
                        Instant.fromEpochMilliseconds(millis)
                            .toLocalDateTime(TimeZone.UTC)
                            .date
                    }.getOrNull()?.let { date -> createdDates[row.id] = date }
                }
                EngineItem(
                    id = row.id,
                    name = row.name,
                    imagePath = row.imagePath,
                    categoryId = row.categoryId,
                    subcategoryId = row.subcategoryId,
                    outfitRole = row.outfitRole,
                    warmthLayer = row.warmthLayer,
                    colorFamilies = colorFamilyMap[row.id] ?: emptySet(),
                    isPatternSolid = patterns.isEmpty() || patterns.all { it == "Solid" },
                    colorHexes = colorHexesMap[row.id] ?: emptyList(),
                    formalityLevel = formalityLevel(occasionNamesMap[row.id] ?: emptyList()),
                    subcategoryName = subcategoryNamesMap[row.id],
                    materials = materialNamesMap[row.id] ?: emptySet(),
                ).withEffectiveWeather(
                    warmthOverride = row.warmthOverride,
                    rainReadyOverride = row.rainReadyOverride,
                    temps = tempMap[row.id],
                    rain = rainMap[row.id],
                )
            }

            val itemsByLogId = wearLogItems.groupBy({ it.outfitLogId }, { it.clothingItemId })
            val historicalLogs = wearLogs.mapNotNull { row ->
                val date = runCatching { LocalDate.parse(row.date.take(10)) }.getOrNull() ?: return@mapNotNull null
                val ids = itemsByLogId[row.id].orEmpty()
                if (ids.isEmpty()) return@mapNotNull null
                val hasWeather = row.temperatureLow != null ||
                    row.temperatureHigh != null ||
                    row.precipitationMm != null ||
                    row.windSpeedKmh != null
                val logWeather = if (hasWeather) {
                    EngineWeather(
                        tempLowC = row.temperatureLow,
                        tempHighC = row.temperatureHigh,
                        isRaining = (row.precipitationMm ?: 0.0) > 1.0,
                        isWindy = (row.windSpeedKmh ?: 0.0) > 30.0,
                    )
                } else {
                    null
                }
                HistoricalWearLog(
                    logId = row.id,
                    date = date,
                    itemIds = ids,
                    weather = logWeather,
                )
            }

            val neighbors = buildItemNeighbors(embeddingsMap)
            TasteWeightTrainer.trainFromHistory(
                items = engineItems,
                logs = historicalLogs,
                createdDates = createdDates,
                itemNeighbors = neighbors,
                engine = engine,
            ).weights
        }
    }

    companion object {
        internal const val TASTE_WEIGHTS_SCHEMA_VERSION = "v5"

        /**
         * Learned taste is paused (#142): suggestions use [TasteWeights.DEFAULT], which already
         * includes the co-wear habit at default strength. On real histories, learned weights made
         * suggestions worse (dropped shoes) because training compares cores with fixed extras
         * while serving also uses the weights to choose extras. The trainer stays built and
         * tested; turn this back on only after a redesign passes the realistic-history
         * scoreboard.
         */
        internal const val LEARNED_TASTE_ENABLED = false
    }

    // -------------------------------------------------------------------------
    // Utilities
    // -------------------------------------------------------------------------

    /**
     * Resolves a relative image path to an absolute path string for Coil.
     *
     * Returns null when [path] is null so the UI can show a placeholder.
     */
    fun resolveImage(path: String?): String? = path?.let(imagePathResolver::absolutePath)
}

// -------------------------------------------------------------------------
// Save result
// -------------------------------------------------------------------------

/** What "Save outfit" came to. */
enum class SaveResult { Saved, Failed }
