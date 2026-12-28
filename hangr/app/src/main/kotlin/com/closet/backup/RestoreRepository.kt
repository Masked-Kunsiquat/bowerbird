package com.closet.backup

import android.content.Context
import android.net.Uri
import com.closet.core.data.ClothingDatabase
import com.closet.core.data.builderFor
import com.closet.core.data.checkedSchemaVersion
import com.closet.core.data.openOnce
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import timber.log.Timber

/**
 * Prepares a restore from a `.hangr` backup: unpacks it, checks that it is complete and sound, and
 * commits it. Nothing of the wardrobe in use changes here. The caller restarts the process, and
 * `ClosetApp` puts the files in place before anything opens them ([RestoreSwap.finish]).
 *
 * API keys are locked to the device and are never in a backup; the screen says to enter them again.
 */
class RestoreRepository(
    private val context: Context,
    private val json: Json,
) {
    /** Success means the backup is ready to be put in place by a restart. [onProgress] is called on IO. */
    suspend fun restore(sourceUri: Uri, onProgress: (BackupProgress) -> Unit): Result<Unit> {
        val swap = restoreSwap(context)
        var committed = false
        // One at a time: they unpack into the same folder.
        if (!running.tryLock()) return Result.failure(Exception("Another restore is still running"))
        return try {
            withContext(Dispatchers.IO) {
                onProgress(BackupProgress.Running("Unpacking backup", 0, 0))
                val backup = context.contentResolver.openInputStream(sourceUri) ?: throw Exception("Could not open backup file")
                backup.use { swap.unpack(it) }
                onProgress(BackupProgress.Running("Checking backup", 0, 0))
                checkBackup(swap.unpacked, json, ClothingDatabase.VERSION, ::checkedSchemaVersion)
                openLikeTheApp(File(swap.unpacked, RestoreSwap.DATABASE))
                ensureActive()
                swap.commit()
                committed = true
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            // Canceled just after the commit: the wardrobe stays as it is. An earlier restore that waits
            // for the restart is not this one's to undo.
            if (committed) swap.discard()
            throw e
        } catch (e: Exception) {
            Timber.tag("RestoreRepository").e(e, "Restore failed")
            Result.failure(e)
        } finally {
            // Gone already when it was committed.
            swap.unpacked.deleteRecursively()
            running.unlock()
        }
    }

    /**
     * Opens the unpacked [database] as the app will after the restart, so one it can't use (tables
     * missing, a migration that fails) is refused while the old wardrobe is still there. It is
     * upgraded on the way.
     */
    private suspend fun openLikeTheApp(database: File) {
        try {
            ClothingDatabase.builderFor(context, database.path).openOnce()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw Exception("Invalid backup: Hangr can't open its database", e)
        }
        if (File(database.path + "-wal").length() > 0) throw Exception("The backup's database could not be prepared")
    }

    private companion object {
        val running = Mutex()
    }
}

/** The app's one [RestoreSwap], over its own files and database. */
fun restoreSwap(context: Context) = RestoreSwap(context.filesDir, context.getDatabasePath(RestoreSwap.DATABASE))

/**
 * Throws unless [folder], an unpacked backup, has everything it says it has and this app can open it:
 * a manifest, a sound database no newer than [appSchema], as many photos as the manifest counted, and
 * files and folders where they belong.
 */
internal fun checkBackup(folder: File, json: Json, appSchema: Int, schemaVersion: (String) -> Int) {
    val manifestFile = File(folder, "manifest.json")
    if (!manifestFile.isFile) throw Exception("Invalid backup: manifest.json not found")
    val manifest = json.decodeFromString<BackupManifest>(manifestFile.readText())
    val database = File(folder, RestoreSwap.DATABASE)
    if (!database.isFile) throw Exception("Invalid backup: closet.db not found")
    val backupSchema = maxOf(manifest.schemaVersion, schemaVersion(database.path))
    for (suffix in listOf("-wal", "-shm")) File(database.path + suffix).delete()
    if (backupSchema > appSchema) {
        throw Exception(
            "Backup was created with a newer version of the app (backup schema $backupSchema, app schema $appSchema). " +
                "Update the app to restore this backup.",
        )
    }
    val imageFolder = File(folder, RestoreSwap.IMAGES)
    val preferences = File(folder, "prefs")
    if (listOf(imageFolder, preferences).any { it.exists() && !it.isDirectory } || preferences.listFiles().orEmpty().any { !it.isFile }) {
        throw Exception("Invalid backup: unexpected files")
    }
    val images = imageFolder.listFiles().orEmpty().count { it.isFile }
    if (images < manifest.imageCount) {
        throw Exception("The backup is incomplete: it has $images of its ${manifest.imageCount} photos.")
    }
}
