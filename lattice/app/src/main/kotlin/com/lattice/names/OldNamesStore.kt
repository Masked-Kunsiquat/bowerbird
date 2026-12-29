package com.lattice.names

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.lattice.core.data.settings.NotThem
import com.lattice.core.data.settings.OldNamesSettings
import java.io.IOException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen

private val Context.oldNamesStore by preferencesDataStore(name = "old_names")

private val TURNED_DOWN = stringSetPreferencesKey("turned_down")

/** The names in old entries that were turned down (#48), as numbers only, in their own DataStore ("old_names"). Not backed up. */
class OldNamesStore internal constructor(
    private val store: DataStore<Preferences>,
    private val firstRetryMs: Long = 1_000,
) : OldNamesSettings {

    constructor(context: Context) : this(context.applicationContext.oldNamesStore)

    /** An unreadable file counts as empty: the names are offered again. It is then tried again, ever more slowly. */
    override val turnedDown: Flow<Set<NotThem>> = store.data
        .map { it[TURNED_DOWN].orEmpty().mapNotNullTo(HashSet(), ::notThem) as Set<NotThem> }
        .retryWhen { e, attempt ->
            if (e !is IOException) return@retryWhen false
            emit(emptySet())
            delay(firstRetryMs shl attempt.coerceAtMost(MAX_BACKOFF_STEPS).toInt())
            true
        }
        .distinctUntilChanged()

    override suspend fun turnDown(names: Collection<NotThem>) {
        store.edit { it[TURNED_DOWN] = it[TURNED_DOWN].orEmpty() + names.map(::stored) }
    }

    override suspend fun takeBack(names: Collection<NotThem>) {
        store.edit { it[TURNED_DOWN] = it[TURNED_DOWN].orEmpty() - names.map(::stored).toSet() }
    }
}

/** The wait doubles this many times, so tries settle at about one a minute. */
private const val MAX_BACKOFF_STEPS = 6L

private fun stored(name: NotThem) = "${name.entryId}:${name.entryCreatedAt}:${name.personId}"

private fun notThem(stored: String): NotThem? {
    val (entry, createdAt, person) = stored.split(':').map { it.toLongOrNull() ?: return null }.takeIf { it.size == 3 } ?: return null
    return NotThem(entry, createdAt, person)
}
