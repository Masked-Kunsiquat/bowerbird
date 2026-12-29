package com.lattice.names

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.lattice.core.data.settings.NotThem
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class OldNamesStoreTest {
    @get:Rule val folder = TemporaryFolder()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val data by lazy { PreferenceDataStoreFactory.create(scope = scope) { folder.root.resolve("old_names.preferences_pb") } }

    @After fun tearDown() = scope.cancel()

    @Test fun whatIsTurnedDownIsKeptUntilItIsTakenBack() = runBlocking {
        val store = OldNamesStore(data)
        assertEquals(emptySet<NotThem>(), store.turnedDown.first())
        val mira = NotThem(1, 100, 7)
        val sam = NotThem(1, 100, 8)
        store.turnDown(listOf(mira))
        store.turnDown(listOf(sam))
        assertEquals(setOf(mira, sam), store.turnedDown.first())
        store.takeBack(listOf(mira))
        assertEquals(setOf(sam), store.turnedDown.first())
    }

    @Test fun anUnreadableFileCountsAsEmptyAndIsReadAgain() = runBlocking {
        OldNamesStore(data).turnDown(listOf(NotThem(1, 100, 7)))
        var failures = 1
        val flaky = object : DataStore<Preferences> by data {
            override val data: Flow<Preferences> = flow {
                if (failures-- > 0) throw IOException("unreadable")
                emitAll(this@OldNamesStoreTest.data.data)
            }
        }
        assertEquals(listOf(emptySet(), setOf(NotThem(1, 100, 7))), OldNamesStore(flaky, firstRetryMs = 1).turnedDown.take(2).toList())
    }

    @Test fun aLineItCannotReadIsLeftOut() = runBlocking {
        data.edit { it[stringSetPreferencesKey("turned_down")] = setOf("1:100:7", "1:100", "x:1:2", "") }
        assertEquals(setOf(NotThem(1, 100, 7)), OldNamesStore(data).turnedDown.first())
    }
}
