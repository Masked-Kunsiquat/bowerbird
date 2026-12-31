package com.closet.core.data.repository

import com.closet.core.data.dao.NewOrExistingLog
import com.closet.core.data.util.DataResult
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.LocalDate

/** "Wear today" on a suggested outfit, for the suggestions and the assistant: the journal entry, and taking it back. */
@MustUseReturnValues
class SuggestionWearer(
    private val logRepository: LogRepository,
    private val weatherRepository: WeatherRepository,
) {
    /** Logs the outfit on [day] with that day's weather, or without it when the forecast is off, fails or takes too long. */
    suspend fun wear(itemIds: List<Long>, day: LocalDate): DataResult<NewOrExistingLog> {
        val forecast = withTimeoutOrNull(FORECAST_WAIT) { weatherRepository.getForecast() }
        return logRepository.wearSuggestion(itemIds, day, (forecast as? DataResult.Success)?.data.orEmpty())
    }

    suspend fun undo(logId: Long): DataResult<Unit> = logRepository.deleteLog(logId)

    private companion object {
        val FORECAST_WAIT = 3.seconds
    }
}
