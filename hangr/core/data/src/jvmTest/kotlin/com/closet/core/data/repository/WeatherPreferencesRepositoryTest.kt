package com.closet.core.data.repository

import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.closet.core.data.model.WeatherService
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/** What `weather_prefs`, the file every backup takes, holds (#341). */
class WeatherPreferencesRepositoryTest {
    private val backedUp = MemoryStore()
    private val secrets = InMemorySecretStore()
    private val repository = WeatherPreferencesRepository(backedUp, MemoryStore(), secrets)

    private suspend fun backedUpNames() = backedUp.data.first().asMap().keys.map { it.name }.toSet()

    /** The file as 0.11.0 wrote it. */
    private suspend fun writeOldFile() {
        repository.setWeatherService(WeatherService.Google)
        backedUp.edit {
            it[stringPreferencesKey("google_api_key")] = "old-key"
            it[stringPreferencesKey("cached_forecast_json")] = "[]"
            it[doublePreferencesKey("cached_latitude")] = 1.0
            it[doublePreferencesKey("cached_longitude")] = 2.0
        }
    }

    @Test fun theKeyAndTheLocationNeverReachTheBackedUpFile() = runBlocking {
        repository.setWeatherService(WeatherService.Google)
        repository.setGoogleApiKey("key")
        repository.saveCache("[]", 1L, 1.0, 2.0, WeatherService.Google)
        assertEquals(setOf("weather_service"), backedUpNames())
        assertEquals("key", repository.getGoogleApiKey().first())
        assertEquals(1.0, repository.getCacheSnapshot().latitude)
    }

    @Test fun anOldFileGivesUpItsKeyAndLocation() = runBlocking {
        writeOldFile()
        assertTrue(repository.movePrivateValuesOut())
        assertEquals(setOf("weather_service"), backedUpNames())
        assertEquals("old-key", repository.getGoogleApiKey().first())
        assertEquals(WeatherService.Google, repository.getWeatherService().first())
    }

    @Test fun aRestoredOldBackupDoesNotReplaceTheKeyInUse() = runBlocking {
        repository.setGoogleApiKey("new-key")
        writeOldFile()
        assertTrue(repository.movePrivateValuesOut())
        assertEquals("new-key", repository.getGoogleApiKey().first())
        assertEquals(setOf("weather_service"), backedUpNames())
    }

    @Test fun aClearedKeyDoesNotComeBackFromAnOldFile() = runBlocking {
        writeOldFile()
        repository.setGoogleApiKey("new-key")
        repository.setGoogleApiKey("")
        assertTrue(repository.movePrivateValuesOut())
        assertEquals("", repository.getGoogleApiKey().first())
    }

    @Test fun aKeyThatCannotBeMovedStaysAndIsReported() = runBlocking {
        writeOldFile()
        val refusing = object : SecretStore by secrets {
            override suspend fun setGoogleWeatherKey(key: String) = false
        }
        assertFalse(WeatherPreferencesRepository(backedUp, MemoryStore(), refusing).movePrivateValuesOut())
        assertEquals(setOf("weather_service", "google_api_key"), backedUpNames())
    }
}
