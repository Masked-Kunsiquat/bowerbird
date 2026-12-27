package com.closet.core.data

import androidx.sqlite.driver.bundled.BundledSQLiteDriver

/**
 * The schema version of the database file at [path], which is not the app's own open database.
 * Throws when SQLite can't read it or finds damage. Opening it may leave `-wal` and `-shm` files.
 */
fun checkedSchemaVersion(path: String): Int {
    val connection = BundledSQLiteDriver().open(path)
    try {
        connection.prepare("PRAGMA quick_check(1)").use { check ->
            check.step()
            val found = check.getText(0)
            check(found == "ok") { "The database is damaged: $found" }
        }
        return connection.prepare("PRAGMA user_version").use { version ->
            version.step()
            version.getLong(0).toInt()
        }
    } finally {
        connection.close()
    }
}
