package com.closet.core.data

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import java.io.File
import java.io.RandomAccessFile
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails

class DatabaseFileTest {
    private val folder = createTempDirectory("database-file").toFile()
    private val file = File(folder, "closet.db")

    @AfterTest
    fun tearDown() {
        folder.deleteRecursively()
    }

    private fun write() {
        val connection = BundledSQLiteDriver().open(file.path)
        connection.execSQL("CREATE TABLE clothing_items (id INTEGER PRIMARY KEY, name TEXT)")
        connection.execSQL(
            "WITH RECURSIVE n(i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM n WHERE i < 2000) INSERT INTO clothing_items SELECT i, 'thing ' || i FROM n",
        )
        connection.execSQL("PRAGMA user_version = 4")
        connection.close()
    }

    @Test
    fun `a sound file gives its schema version`() {
        write()
        assertEquals(4, checkedSchemaVersion(file.path))
    }

    @Test
    fun `a cut-off file is refused`() {
        write()
        RandomAccessFile(file, "rw").use { it.setLength(file.length() / 2) }
        assertFails { checkedSchemaVersion(file.path) }
    }

    @Test
    fun `an empty file and another app's database are refused`() {
        file.createNewFile()
        assertFails { checkedSchemaVersion(file.path) }

        file.delete()
        BundledSQLiteDriver().open(file.path).run {
            execSQL("CREATE TABLE something_else (id INTEGER PRIMARY KEY)")
            execSQL("PRAGMA user_version = 4")
            close()
        }
        assertFails { checkedSchemaVersion(file.path) }
    }

    @Test
    fun `a wardrobe without a version is refused`() {
        BundledSQLiteDriver().open(file.path).run {
            execSQL("CREATE TABLE clothing_items (id INTEGER PRIMARY KEY)")
            close()
        }
        assertFails { checkedSchemaVersion(file.path) }
    }

    @Test
    fun `a file that is no database is refused`() {
        file.writeText("not a database, but long enough to look like something ".repeat(40))
        assertFails { checkedSchemaVersion(file.path) }
    }
}
