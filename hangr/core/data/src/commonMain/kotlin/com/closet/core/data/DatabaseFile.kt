package com.closet.core.data

import androidx.sqlite.driver.bundled.BundledSQLiteDriver

/**
 * The schema version of the database file at [path], which is not the app's own open database.
 * Throws when SQLite can't read it, finds damage, or it is no wardrobe (SQLite takes an empty file for
 * an empty database). Opening it may leave `-wal` and `-shm` files.
 */
fun checkedSchemaVersion(path: String): Int {
    val connection = BundledSQLiteDriver().open(path)
    try {
        connection.prepare("PRAGMA quick_check(1)").use { check ->
            check.step()
            val found = check.getText(0)
            check(found == "ok") { "The database is damaged: $found" }
        }
        connection.prepare("SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name = 'clothing_items'").use { table ->
            table.step()
            check(table.getLong(0) == 1L) { "The database holds no wardrobe" }
        }
        return connection.prepare("PRAGMA user_version").use { version ->
            version.step()
            version.getLong(0).toInt().also { check(it > 0) { "The database has no version" } }
        }
    } finally {
        connection.close()
    }
}
