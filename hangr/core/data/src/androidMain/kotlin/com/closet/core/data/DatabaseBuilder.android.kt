package com.closet.core.data

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase

private const val DATABASE_NAME = "closet.db"

/** Android singleton state behind [getDatabase] and [closeAndReset]. */
private object ClothingDatabaseHolder {
    @Volatile
    var instance: ClothingDatabase? = null
}

/**
 * Closes the current database connection and clears the singleton so the next call to
 * [getDatabase] builds a fresh instance. Only device tests use it: a restore replaces the file at
 * start-up, before the database is opened.
 */
fun ClothingDatabase.Companion.closeAndReset() {
    synchronized(ClothingDatabaseHolder) {
        ClothingDatabaseHolder.instance?.close()
        ClothingDatabaseHolder.instance = null
    }
}

/** A builder for a wardrobe in another file than the app's own, such as an unpacked backup. */
fun ClothingDatabase.Companion.builderFor(context: Context, path: String): RoomDatabase.Builder<ClothingDatabase> =
    Room.databaseBuilder<ClothingDatabase>(context.applicationContext, path).configureClosetDatabase()

/**
 * Returns the singleton [ClothingDatabase] instance, creating it if needed. The file is
 * `closet.db` under [Context.getDatabasePath], the same file backup and restore copy.
 * [configureClosetDatabase] registers seeding, the unique partial index and the
 * category-consistency triggers.
 */
fun ClothingDatabase.Companion.getDatabase(context: Context): ClothingDatabase {
    return ClothingDatabaseHolder.instance ?: synchronized(ClothingDatabaseHolder) {
        ClothingDatabaseHolder.instance ?: run {
            val appContext = context.applicationContext
            val instance = Room.databaseBuilder<ClothingDatabase>(
                appContext,
                appContext.getDatabasePath(DATABASE_NAME).absolutePath,
            )
                .configureClosetDatabase()
                .build()
            ClothingDatabaseHolder.instance = instance
            instance
        }
    }
}
