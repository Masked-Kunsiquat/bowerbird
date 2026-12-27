package com.closet.backup

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.channels.FileChannel
import java.nio.file.AccessDeniedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.nio.file.StandardOpenOption.READ
import java.util.zip.ZipInputStream

/**
 * Puts a restored backup in place so that an interruption at any point leaves either the old wardrobe
 * or the new one, never a mix (#281).
 *
 * 1. [unpack] writes the backup to a folder of its own. The wardrobe in use is not touched.
 * 2. [commit], after the caller checked the unpacked files, renames that folder to `restore_ready`.
 *    This one rename decides: before it the restore never happened, after it the restore will be finished.
 * 3. [finish] runs at the next start, before anything opens the database, the photos or the preferences.
 *    It moves the files over the old ones. Each move can be repeated, so a start that is cut short is
 *    completed by the one after it.
 *
 * [syncFolder] waits until the renames in a folder are on the disk, and throws when the disk can't do it.
 * [beforeStep] is called before every change to the files; tests stop there.
 */
class RestoreSwap(
    private val filesDir: File,
    private val databaseFile: File,
    private val syncFolder: (File) -> Unit = ::syncToDisk,
    private val beforeStep: () -> Unit = {},
) {
    /** Where [unpack] puts the backup: `closet.db`, `images/`, `prefs/` and `manifest.json`. */
    val unpacked = File(filesDir, "restore_temp")
    private val ready = File(filesDir, "restore_ready")
    private val discarded = File(filesDir, "restore_old")

    /** Unpacks [backup] into an empty [unpacked]. An entry that points outside that folder is refused. */
    fun unpack(backup: InputStream) {
        delete(unpacked)
        val root = unpacked.canonicalFile
        root.mkdirs()
        ZipInputStream(backup).use { zip ->
            generateSequence { zip.nextEntry }.forEach { entry ->
                val target = File(root, entry.name.trimStart('/', '\\')).canonicalFile
                if (!target.path.startsWith(root.path + File.separator)) throw IOException("Invalid backup: unexpected file path")
                beforeStep()
                if (entry.isDirectory) {
                    target.mkdirs()
                } else {
                    target.parentFile?.mkdirs()
                    FileOutputStream(target).use { out ->
                        zip.copyTo(out)
                        // On the disk before [commit] says so, or a power cut could leave empty files.
                        out.fd.sync()
                    }
                }
            }
        }
    }

    /** Decides for the unpacked backup. A backup committed earlier and not yet finished is dropped. */
    fun commit() {
        check(File(unpacked, DATABASE).isFile) { "no database to restore" }
        // Its photos replace all photos, also when it has none.
        val images = File(unpacked, IMAGES)
        images.mkdirs()
        check(images.isDirectory) { "no folder for the photos" }
        discard()
        beforeStep()
        move(unpacked, ready)
        try {
            sync(filesDir)
        } catch (e: IOException) {
            discard()
            throw e
        }
    }

    /** Undoes a [commit] that [finish] has not acted on. */
    fun discard() {
        delete(discarded)
        // Renamed first: a half-deleted `restore_ready` would be finished at the next start.
        if (ready.exists()) {
            beforeStep()
            move(ready, discarded)
            delete(discarded)
        }
    }

    /**
     * Completes a committed restore, if there is one, and clears what an interrupted one left. When it
     * throws, the app must not go on: the wardrobe may be half replaced, and the next start replaces
     * whatever is changed until then. A leftover that can't be deleted harms nothing and doesn't throw.
     */
    fun finish(): Boolean {
        clear(discarded)
        clear(unpacked)
        if (!ready.exists()) return false

        val database = File(ready, DATABASE)
        if (database.exists()) {
            // The old database's journal must not be applied to the new one.
            for (suffix in listOf("-wal", "-shm", "-journal")) delete(File(databaseFile.path + suffix))
            databaseFile.parentFile?.mkdirs()
            beforeStep()
            move(database, databaseFile)
        }
        val images = File(ready, IMAGES)
        if (images.exists()) {
            val current = File(filesDir, "closet_images")
            delete(current)
            beforeStep()
            move(images, current)
        }
        for (name in PREFERENCES) {
            val stored = File(ready, "prefs/$name.pb")
            if (!stored.exists()) continue
            val current = File(filesDir, "datastore/$name.preferences_pb")
            current.parentFile?.mkdirs()
            beforeStep()
            move(stored, current)
        }
        try {
            for (folder in listOf(databaseFile.parentFile, File(filesDir, "datastore"), filesDir)) sync(folder)
        } catch (_: IOException) {
            // Everything is in place, but maybe not on the disk yet: `restore_ready` stays, and the next
            // start does what is left of this again.
            return true
        }
        clear(ready)
        return true
    }

    private fun clear(leftover: File) {
        try {
            delete(leftover)
        } catch (_: IOException) {
            // Tried again at the next start, and by the next restore.
        }
    }

    private fun sync(folder: File?) {
        if (folder != null && folder.isDirectory) syncFolder(folder)
    }

    private fun move(from: File, to: File) {
        Files.move(from.toPath(), to.toPath(), REPLACE_EXISTING, ATOMIC_MOVE)
    }

    private fun delete(file: File) {
        if (!file.exists()) return
        file.walkBottomUp().forEach {
            beforeStep()
            Files.deleteIfExists(it.toPath())
        }
    }

    companion object {
        const val DATABASE = "closet.db"
        const val IMAGES = "images"
        private val PREFERENCES = listOf("closet_prefs", "ai_prefs", "weather_prefs")
    }
}

private fun syncToDisk(folder: File) {
    val channel = try {
        FileChannel.open(folder.toPath(), READ)
    } catch (_: AccessDeniedException) {
        return // A system that opens no folders (Windows, in tests): the renames still reach the disk in their order.
    }
    channel.use { it.force(true) }
}
