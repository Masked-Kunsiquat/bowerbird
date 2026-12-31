package com.closet.core.ui.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.closet.core.data.repository.createPreferencesDataStore
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class PreferencesRepositoryTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val dataStore: DataStore<Preferences> = createPreferencesDataStore(
        Files.createTempDirectory("ui-prefs").resolve("closet_prefs.preferences_pb").toString(),
        scope,
    )
    private val repo = PreferencesRepository(dataStore)

    @AfterTest fun tearDown() = scope.cancel()

    @Test fun defaults() = runBlocking {
        assertNull(repo.lastHandledBatchId.first())
        assertNull(repo.lastHandledColorRedetectId.first())
    }

    @Test fun lastHandledBatchIdRoundTrips() = runBlocking {
        assertTrue(repo.setLastHandledBatchId("b1").isSuccess)
        assertEquals("b1", repo.lastHandledBatchId.first())
    }

    /** What versions before #323 stored for the look, also in an old backup, is ignored and harms nothing. */
    @Test fun anOldAccentAndSwitchDoNoHarm() = runBlocking {
        dataStore.edit {
            it[stringPreferencesKey("accent")] = "Coral"
            it[booleanPreferencesKey("dynamic_color")] = false
            it[stringPreferencesKey("last_handled_batch_id")] = "b1"
        }
        assertEquals("b1", repo.lastHandledBatchId.first())
        assertTrue(repo.setLastHandledBatchId("b2").isSuccess)
        assertEquals("b2", repo.lastHandledBatchId.first())
    }

    @Test fun lastHandledColorRedetectIdRoundTripsSeparatelyFromBatch() = runBlocking {
        assertTrue(repo.setLastHandledColorRedetectId("c1").isSuccess)
        assertEquals("c1", repo.lastHandledColorRedetectId.first())
        assertNull(repo.lastHandledBatchId.first())
    }
}
