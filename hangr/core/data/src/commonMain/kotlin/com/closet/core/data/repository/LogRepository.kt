package com.closet.core.data.repository

import co.touchlab.kermit.Logger
import com.closet.core.data.dao.CalendarDay
import com.closet.core.data.dao.ItemWearLog
import com.closet.core.data.dao.LogDao
import com.closet.core.data.dao.LogPiece
import com.closet.core.data.dao.NewOrExistingLog
import com.closet.core.data.dao.OutfitLogWithMeta
import com.closet.core.data.model.DailyForecast
import com.closet.core.data.model.OutfitLogEntity
import com.closet.core.data.model.WeatherCondition
import com.closet.core.data.time.AppClock
import com.closet.core.data.util.AppError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate
import shared.base.result.DataResult

/**
 * Repository for Outfit Log (Journal) operations.
 * Manages the history of what was worn and when, including weather data and notes.
 * Parity: This is the native equivalent of Outfit logs section in hangr/db/queries.ts.
 */
@MustUseReturnValues
class LogRepository(
    private val logDao: LogDao,
    private val clock: AppClock,
) {
    /**
     * Retrieves all outfit logs for a specific date (e.g., "2024-03-20").
     * @param date The date string in YYYY-MM-DD format.
     * @return A [Flow] emitting a list of [OutfitLogWithMeta].
     */
    fun getLogsByDate(date: String): Flow<List<OutfitLogWithMeta>> =
        logDao.getLogsByDate(date)

    /** The clothes worn on [date], for showing each log's pieces. */
    fun getLogPiecesByDate(date: String): Flow<List<LogPiece>> = logDao.getLogPiecesByDate(date)

    /**
     * Logs an outfit as worn on today's date (device local time, YYYY-MM-DD).
     *
     * Wear count for every clothing item in the outfit is automatically reflected
     * in the next emissions from clothing queries, because wear_count is computed
     * as COUNT(DISTINCT outfit_logs.id) at query time — no extra write is required.
     *
     * @param outfitId The ID of the outfit that was worn.
     * @return The new log row ID in [DataResult.Success], or [DataResult.Error].
     */
    suspend fun wearOutfitToday(outfitId: Long): DataResult<Long> {
        val today = try {
            clock.today().toString()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Logger.withTag("LogRepository").e(e) { "Error reading today's date for outfit $outfitId" }
            return DataResult.Error(AppError.Unexpected(e))
        }
        return wearOutfitOnDate(outfitId, today)
    }

    /**
     * Logs an outfit as worn on [date] (YYYY-MM-DD). Idempotent — returns the existing
     * log ID if the outfit was already logged for that date (weather fields are not
     * overwritten on the existing row).
     *
     * @param outfitId The ID of the outfit that was worn.
     * @param date The date to log, in YYYY-MM-DD format.
     * @param temperatureLow Optional low temperature (°C) to pre-populate from forecast.
     * @param temperatureHigh Optional high temperature (°C) to pre-populate from forecast.
     * @param weatherCondition Optional weather condition to pre-populate from forecast.
     * @param precipitationMm Optional precipitation amount (mm) to pre-populate from forecast.
     * @param windSpeedKmh Optional wind speed (km/h) to pre-populate from forecast.
     * @return The log row ID in [DataResult.Success], or [DataResult.Error].
     */
    suspend fun wearOutfitOnDate(
        outfitId: Long,
        date: String,
        temperatureLow: Double? = null,
        temperatureHigh: Double? = null,
        weatherCondition: WeatherCondition? = null,
        precipitationMm: Double? = null,
        windSpeedKmh: Double? = null,
    ): DataResult<Long> = try {
        val logId = logDao.getOrCreateLog(
            OutfitLogEntity(
                outfitId = outfitId,
                date = date,
                temperatureLow = temperatureLow,
                temperatureHigh = temperatureHigh,
                weatherCondition = weatherCondition,
                precipitationMm = precipitationMm,
                windSpeedKmh = windSpeedKmh,
            ),
        )
        DataResult.Success(logId)
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        Logger.withTag("LogRepository").e(e) { "Error logging wear for outfit $outfitId on $date" }
        DataResult.Error(AppError.DatabaseError.QueryError(e))
    }

    /**
     * Logs one or more individual items as worn today without associating them with a saved outfit.
     *
     * Creates an [OutfitLogEntity] with a null [OutfitLogEntity.outfitId] and snapshots [itemIds]
     * into [outfit_log_items]. Each item's wear count is automatically reflected in the next
     * emission from clothing queries because wear_count is computed at query time.
     *
     * @param itemIds The IDs of the clothing items that were worn.
     * @return The new log row ID in [DataResult.Success], or [DataResult.Error].
     */
    suspend fun wearItemsToday(itemIds: List<Long>): DataResult<Long> = try {
        val logId = logDao.getOrCreateAdHocLogAndSnapshot(
            date = clock.today().toString(),
            itemIds = itemIds,
        )
        DataResult.Success(logId)
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        Logger.withTag("LogRepository").e(e) { "Error logging ad-hoc wear for items $itemIds" }
        DataResult.Error(AppError.DatabaseError.QueryError(e))
    }

    /** Saves an edited log: its notes and weather condition. Everything else about it stays. */
    suspend fun updateNotesAndCondition(logId: Long, notes: String?, weatherCondition: WeatherCondition?): DataResult<Unit> =
        write("saving log $logId") { logDao.updateNotesAndCondition(logId, notes, weatherCondition) }

    /**
     * Deletes an outfit log entry by its unique ID.
     * @param logId The ID of the log entry to remove.
     */
    suspend fun deleteLog(logId: Long): DataResult<Unit> =
        write("deleting log $logId") { logDao.deleteLogById(logId) }

    /**
     * Marks a specific log entry as the "Outfit of the Day" (OOTD) for its date.
     * This is an atomic operation that clears any existing OOTD for that date.
     * @param logId The ID of the log entry.
     * @param date The date string (YYYY-MM-DD).
     */
    suspend fun setOotd(logId: Long, date: String): DataResult<Unit> =
        write("marking log $logId as the outfit of the day") { logDao.setOotd(logId, date) }

    /**
     * Clears the "Outfit of the Day" status for all logs on a specific date.
     * @param date The date string (YYYY-MM-DD).
     */
    suspend fun clearOotd(date: String): DataResult<Unit> =
        write("clearing the outfit of the day on $date") { logDao.clearOotdForDate(date) }

    /**
     * Returns a chronological (most-recent-first) list of every log in which [itemId] was worn.
     * @param itemId The ID of the clothing item.
     * @return A [Flow] emitting a list of [ItemWearLog].
     */
    fun getLogsForItem(itemId: Long): Flow<List<ItemWearLog>> =
        logDao.getLogsForItem(itemId)

    /**
     * Retrieves a monthly summary of logged days for the calendar view.
     * @param yearMonth The year and month string in YYYY-MM format.
     * @return A [Flow] emitting a list of [CalendarDay] summary objects.
     */
    fun getCalendarDaysForMonth(yearMonth: String): Flow<List<CalendarDay>> {
        val startDate = "$yearMonth-01"
        val endDate = "$yearMonth-31" // SQLite handles 31 safely even for shorter months
        return logDao.getCalendarDaysInRange(startDate, endDate)
    }

    /**
     * Logs a suggested outfit as worn on [day], as an entry of its own, with that day's weather when [forecast] has it.
     * Nothing is added to the saved outfits (#310). The same pieces suggested and worn twice in a day count once.
     */
    suspend fun wearSuggestion(itemIds: List<Long>, day: LocalDate, forecast: List<DailyForecast>): DataResult<NewOrExistingLog> = try {
        val weather = forecast.find { it.date == day }
        DataResult.Success(
            logDao.insertNamedAdHocLog(
                OutfitLogEntity(
                    outfitId = null,
                    date = day.toString(),
                    temperatureLow = weather?.tempLow,
                    temperatureHigh = weather?.tempHigh,
                    weatherCondition = weather?.condition,
                    precipitationMm = weather?.precipitationMm,
                    windSpeedKmh = weather?.windSpeedKmh,
                ),
                itemIds,
                SUGGESTED_OUTFIT,
            ),
        )
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        Logger.withTag("LogRepository").e(e) { "Error logging a suggested outfit" }
        DataResult.Error(AppError.DatabaseError.QueryError(e))
    }

    /** Runs a write that has nothing to give back. [what] is for the log: ids and dates, never a note's text. */
    private suspend fun write(what: String, block: suspend () -> Unit): DataResult<Unit> = try {
        block()
        DataResult.Success(Unit)
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        Logger.withTag("LogRepository").e(e) { "Error $what" }
        DataResult.Error(AppError.DatabaseError.QueryError(e))
    }

    companion object {
        /** What the journal calls a suggestion that was worn; stored with the log, like a saved outfit's name. */
        const val SUGGESTED_OUTFIT = "Suggested outfit"
    }
}
