package com.closet.core.ui.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Repository for persisting and retrieving user preferences via [DataStore].
 *
 * Backed by the `closet_prefs` preferences DataStore bound per platform in Koin. All operations are
 * coroutine-safe; reads are exposed as a [Flow] so callers react to changes
 * automatically without polling.
 *
 * Provided as a Koin `single` — inject anywhere via Koin.
 */
class PreferencesRepository(
    private val dataStore: DataStore<Preferences>,
) {
    private val lastHandledBatchIdKey = stringPreferencesKey("last_handled_batch_id")
    private val lastHandledColorRedetectIdKey = stringPreferencesKey("last_handled_color_redetect_id")

    /**
     * The UUID string of the last batch segmentation job the UI acknowledged,
     * used to suppress duplicate snackbars across recompositions. Null when unset.
     */
    val lastHandledBatchId: Flow<String?> = dataStore.data.map { prefs ->
        prefs[lastHandledBatchIdKey]
    }

    suspend fun setLastHandledBatchId(id: String): Result<Unit> = try {
        dataStore.edit { prefs ->
            prefs[lastHandledBatchIdKey] = id
        }
        Result.success(Unit)
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        Result.failure(e)
    }

    /**
     * The id of the last bulk colour re-detect job whose result the UI acknowledged, kept apart
     * from [lastHandledBatchId] so the two snackbars never suppress each other. Null when unset.
     */
    val lastHandledColorRedetectId: Flow<String?> = dataStore.data.map { prefs ->
        prefs[lastHandledColorRedetectIdKey]
    }

    suspend fun setLastHandledColorRedetectId(id: String): Result<Unit> = try {
        dataStore.edit { prefs ->
            prefs[lastHandledColorRedetectIdKey] = id
        }
        Result.success(Unit)
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        Result.failure(e)
    }
}
