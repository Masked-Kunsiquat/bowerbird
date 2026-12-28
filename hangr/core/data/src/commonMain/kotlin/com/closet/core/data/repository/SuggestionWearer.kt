package com.closet.core.data.repository

import com.closet.core.data.dao.NewOrExistingLog
import com.closet.core.data.util.DataResult
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds

/** "Wear today" on a suggested outfit, for the suggestions and the assistant: the journal entry, and taking it back. */
class SuggestionWearer(
    private val logRepository: LogRepository,
    private val weatherRepository: WeatherRepository,
) {
    /** Logs the outfit with the day's weather, or without it when the forecast is off, fails or takes too long. */
    suspend fun wear(itemIds: List<Long>): DataResult<NewOrExistingLog> {
        val forecast = withTimeoutOrNull(FORECAST_WAIT) { weatherRepository.getForecast() }
        return logRepository.wearSuggestionToday(itemIds, (forecast as? DataResult.Success)?.data.orEmpty())
    }

    suspend fun undo(logId: Long) = logRepository.deleteLog(logId)

    private companion object {
        val FORECAST_WAIT = 3.seconds
    }
}
