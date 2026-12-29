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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val Context.oldNamesStore by preferencesDataStore(name = "old_names")

private val TURNED_DOWN = stringSetPreferencesKey("turned_down")

/** The names in old entries that were turned down (#48), as numbers only, in their own DataStore ("old_names"). Not backed up. */
class OldNamesStore internal constructor(private val store: DataStore<Preferences>) : OldNamesSettings {

    constructor(context: Context) : this(context.applicationContext.oldNamesStore)

    /** An unreadable file counts as empty: the names are offered again. */
    override val turnedDown: Flow<Set<NotThem>> = store.data
        .map { it[TURNED_DOWN].orEmpty().mapNotNullTo(HashSet(), ::notThem) as Set<NotThem> }
        .catch { e -> if (e is IOException) emit(emptySet()) else throw e }
        .distinctUntilChanged()

    override suspend fun turnDown(names: Collection<NotThem>) {
        store.edit { it[TURNED_DOWN] = it[TURNED_DOWN].orEmpty() + names.map(::stored) }
    }

    override suspend fun takeBack(names: Collection<NotThem>) {
        store.edit { it[TURNED_DOWN] = it[TURNED_DOWN].orEmpty() - names.map(::stored).toSet() }
    }
}

private fun stored(name: NotThem) = "${name.entryId}:${name.entryCreatedAt}:${name.personId}"

private fun notThem(stored: String): NotThem? {
    val (entry, createdAt, person) = stored.split(':').map { it.toLongOrNull() ?: return null }.takeIf { it.size == 3 } ?: return null
    return NotThem(entry, createdAt, person)
}
