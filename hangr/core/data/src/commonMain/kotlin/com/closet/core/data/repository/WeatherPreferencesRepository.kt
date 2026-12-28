package com.closet.core.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.closet.core.data.model.TemperatureUnit
import com.closet.core.data.model.WeatherService
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Repository for persisting weather feature preferences via [DataStore].
 *
 * Backed by a separate DataStore file (`weather_prefs`) from the main app prefs,
 * keeping weather/network concerns isolated in [com.closet.core.data].
 *
 * All temperature values stored in the DB are canonical °C. [TemperatureUnit]
 * controls display conversion only — never stored values.
 *
 * Provided as a Koin `single`. [weatherDataStore] is the one `weather_prefs` DataStore
 * instance, the Koin single qualified `named(WEATHER_PREFS_NAME)`. It goes into backups, so the
 * Google API key lives in [secretStore], and the last forecast with its location in
 * [cacheDataStore] (`named(WEATHER_CACHE_NAME)`), which no backup takes.
 */
class WeatherPreferencesRepository(
    private val weatherDataStore: DataStore<Preferences>,
    private val cacheDataStore: DataStore<Preferences>,
    private val secretStore: SecretStore,
) {
    private val weatherEnabledKey = booleanPreferencesKey("weather_enabled")
    private val weatherServiceKey = stringPreferencesKey("weather_service")
    private val googleApiKeyKey = stringPreferencesKey("google_api_key") // Where versions up to 0.11.0 kept it.

    /** Held while the key moves or changes, so a move never overwrites a key saved meanwhile. */
    private val changingKey = Mutex()
    private val temperatureUnitKey = stringPreferencesKey("temperature_unit")
    private val cachedForecastJsonKey = stringPreferencesKey("cached_forecast_json")
    private val cachedForecastTimestampKey = longPreferencesKey("cached_forecast_timestamp")
    private val cachedLatitudeKey = doublePreferencesKey("cached_latitude")
    private val cachedLongitudeKey = doublePreferencesKey("cached_longitude")
    private val cachedForecastServiceKey = stringPreferencesKey("cached_forecast_service")

    // ── Weather enabled ──────────────────────────────────────────────────────

    fun getWeatherEnabled(): Flow<Boolean> = weatherDataStore.data.map { prefs ->
        prefs[weatherEnabledKey] ?: false
    }

    suspend fun setWeatherEnabled(enabled: Boolean) {
        weatherDataStore.edit { prefs ->
            prefs[weatherEnabledKey] = enabled
        }
    }

    // ── Service selection ────────────────────────────────────────────────────

    fun getWeatherService(): Flow<WeatherService> = weatherDataStore.data.map { prefs ->
        WeatherService.fromString(prefs[weatherServiceKey] ?: WeatherService.OpenMeteo.name)
    }

    suspend fun setWeatherService(service: WeatherService) {
        weatherDataStore.edit { prefs ->
            prefs[weatherServiceKey] = service.name
        }
    }

    // ── Google API key ───────────────────────────────────────────────────────

    fun getGoogleApiKey(): Flow<String> = secretStore.googleWeatherKeyFlow()

    /** Stores [key], and drops a key an older version left behind: it must not come back later. */
    suspend fun setGoogleApiKey(key: String): Boolean = changingKey.withLock {
        val stored = secretStore.setGoogleWeatherKey(key)
        if (stored && googleApiKeyKey in weatherDataStore.data.first()) {
            weatherDataStore.edit { it.remove(googleApiKeyKey) }
        }
        stored
    }

    /**
     * Clears what versions up to 0.11.0 kept in the backed-up file: the API key, which moves to
     * [secretStore] unless a key is already there, and the last location with its forecast. Runs at
     * every start, because restoring an older backup brings them back, and before every backup.
     *
     * Returns `false` when the key is still in the file, because [secretStore] didn't take it.
     */
    suspend fun movePrivateValuesOut(): Boolean = changingKey.withLock {
        val stored = weatherDataStore.data.first()
        val key = stored[googleApiKeyKey].orEmpty()
        val safe = key.isBlank() ||
            secretStore.googleWeatherKeyFlow().first().isNotBlank() ||
            secretStore.setGoogleWeatherKey(key)
        val leaving = buildList<Preferences.Key<*>> {
            if (safe) add(googleApiKeyKey)
            add(cachedForecastJsonKey)
            add(cachedForecastTimestampKey)
            add(cachedLatitudeKey)
            add(cachedLongitudeKey)
            add(cachedForecastServiceKey)
        }.filter { it in stored }
        if (leaving.isNotEmpty()) weatherDataStore.edit { prefs -> leaving.forEach { prefs.remove(it) } }
        safe
    }

    // ── Temperature unit ─────────────────────────────────────────────────────

    fun getTemperatureUnit(): Flow<TemperatureUnit> = weatherDataStore.data.map { prefs ->
        TemperatureUnit.fromString(prefs[temperatureUnitKey] ?: TemperatureUnit.Celsius.name)
    }

    suspend fun setTemperatureUnit(unit: TemperatureUnit) {
        weatherDataStore.edit { prefs ->
            prefs[temperatureUnitKey] = unit.name
        }
    }

    // ── Forecast cache ───────────────────────────────────────────────────────

    fun getCachedForecastJson(): Flow<String> = cacheDataStore.data.map { prefs ->
        prefs[cachedForecastJsonKey] ?: ""
    }

    fun getCachedForecastTimestamp(): Flow<Long> = cacheDataStore.data.map { prefs ->
        prefs[cachedForecastTimestampKey] ?: 0L
    }

    fun getCachedLatitude(): Flow<Double?> = cacheDataStore.data.map { prefs ->
        prefs[cachedLatitudeKey]
    }

    fun getCachedLongitude(): Flow<Double?> = cacheDataStore.data.map { prefs ->
        prefs[cachedLongitudeKey]
    }

    /** Returns the [WeatherService] that produced the current cached forecast, or null if no cache. */
    fun getCachedForecastService(): Flow<WeatherService?> = cacheDataStore.data.map { prefs ->
        prefs[cachedForecastServiceKey]?.let { WeatherService.fromString(it) }
    }

    /**
     * Reads all cache-related keys in a single atomic DataStore snapshot.
     * Use this instead of multiple individual [first] calls to avoid observing
     * a partially-cleared or partially-written cache state.
     */
    data class CacheSnapshot(
        val forecastJson: String,
        val timestamp: Long,
        val service: WeatherService?,
        val latitude: Double?,
        val longitude: Double?,
    )

    suspend fun getCacheSnapshot(): CacheSnapshot {
        val prefs = cacheDataStore.data.first()
        return CacheSnapshot(
            forecastJson = prefs[cachedForecastJsonKey] ?: "",
            timestamp = prefs[cachedForecastTimestampKey] ?: 0L,
            service = prefs[cachedForecastServiceKey]?.let { WeatherService.fromString(it) },
            latitude = prefs[cachedLatitudeKey],
            longitude = prefs[cachedLongitudeKey],
        )
    }

    /**
     * Writes all cache fields atomically in a single DataStore transaction.
     * Call this after a successful forecast fetch.
     */
    suspend fun saveCache(
        forecastJson: String,
        timestamp: Long,
        latitude: Double,
        longitude: Double,
        service: WeatherService,
    ) {
        cacheDataStore.edit { prefs ->
            prefs[cachedForecastJsonKey] = forecastJson
            prefs[cachedForecastTimestampKey] = timestamp
            prefs[cachedLatitudeKey] = latitude
            prefs[cachedLongitudeKey] = longitude
            prefs[cachedForecastServiceKey] = service.name
        }
    }

    /**
     * Removes all cached forecast data. Called from the "Clear cached forecast"
     * action in Settings.
     */
    suspend fun clearCache() {
        cacheDataStore.edit { prefs ->
            prefs.remove(cachedForecastJsonKey)
            prefs.remove(cachedForecastTimestampKey)
            prefs.remove(cachedLatitudeKey)
            prefs.remove(cachedLongitudeKey)
            prefs.remove(cachedForecastServiceKey)
        }
    }
}
