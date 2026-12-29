package com.lattice.names

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.lattice.core.data.settings.NotThem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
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

    @Test fun aLineItCannotReadIsLeftOut() = runBlocking {
        data.edit { it[stringSetPreferencesKey("turned_down")] = setOf("1:100:7", "1:100", "x:1:2", "") }
        assertEquals(setOf(NotThem(1, 100, 7)), OldNamesStore(data).turnedDown.first())
    }
}
