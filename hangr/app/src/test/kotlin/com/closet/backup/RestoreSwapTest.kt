package com.closet.backup

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RestoreSwapTest {
    @get:Rule val folder = TemporaryFolder()

    private val files get() = File(folder.root, "files")
    private val database get() = File(folder.root, "databases/closet.db")

    private class Stopped : RuntimeException()

    private val old = mapOf(
        "databases/closet.db" to "old wardrobe",
        "databases/closet.db-wal" to "old changes",
        "files/closet_images/a.webp" to "old a",
        "files/closet_images/b.webp" to "old b",
        "files/datastore/ai_prefs.preferences_pb" to "old ai",
        "files/datastore/closet_prefs.preferences_pb" to "old prefs",
        "files/datastore/unrelated.preferences_pb" to "kept",
    )

    /** What a finished restore of [backup] leaves: the backup has no `ai_prefs`, so that one stays. */
    private val new = mapOf(
        "databases/closet.db" to "new wardrobe",
        "files/closet_images/b.webp" to "new b",
        "files/closet_images/c.webp" to "new c",
        "files/datastore/ai_prefs.preferences_pb" to "old ai",
        "files/datastore/closet_prefs.preferences_pb" to "new prefs",
        "files/datastore/unrelated.preferences_pb" to "kept",
    )

    @Before
    fun oldWardrobe() = old.forEach { (path, text) -> write(path, text) }

    private fun write(path: String, text: String) = File(folder.root, path).apply { parentFile!!.mkdirs() }.writeText(text)

    private fun onDisk() = folder.root.walkTopDown().filter { it.isFile }
        .associate { it.relativeTo(folder.root).invariantSeparatorsPath to it.readText() }

    private fun zip(vararg entries: Pair<String, String>) = ByteArrayOutputStream().also { bytes ->
        ZipOutputStream(bytes).use { out ->
            for ((name, text) in entries) {
                out.putNextEntry(ZipEntry(name))
                out.write(text.toByteArray())
            }
        }
    }.toByteArray()

    private val backup = zip(
        "closet.db" to "new wardrobe",
        "images/b.webp" to "new b",
        "images/c.webp" to "new c",
        "prefs/closet_prefs.pb" to "new prefs",
        "manifest.json" to Json.encodeToString(BackupManifest(5, "0.10.0", createdAt = 1, imageCount = 2)),
    )

    /** A swap that is cut off just before its change number [stopAt] to the files. */
    private fun swap(stopAt: Int = Int.MAX_VALUE): RestoreSwap {
        var step = 0
        return RestoreSwap(files, database) { if (++step >= stopAt) throw Stopped() }
    }

    private fun prepared() = swap().run {
        unpack(ByteArrayInputStream(backup))
        commit()
    }

    private val brokenDisk get() = RestoreSwap(files, database, syncFolder = { throw IOException("disk") })

    @Test fun `a commit that may not reach the disk is taken back`() {
        brokenDisk.unpack(ByteArrayInputStream(backup))
        assertThrows(IOException::class.java) { brokenDisk.commit() }
        assertFalse(swap().finish())
        assertEquals(old, onDisk())
    }

    @Test fun `a finished restore that may not have reached the disk is finished again at the next start`() {
        prepared()
        assertTrue(brokenDisk.finish())
        assertTrue("it is still there to repeat", File(files, "restore_ready").exists())
        assertTrue(swap().finish())
        assertEquals(new, onDisk())
    }

    /** Runs [work] cut off at every step in turn, starts the app again, and hands on what is on the disk then. */
    private fun atEveryStep(before: () -> Unit = {}, work: (RestoreSwap) -> Unit, after: (Map<String, String>) -> Unit): Int {
        var stops = 0
        while (true) {
            folder.root.listFiles()!!.forEach { it.deleteRecursively() }
            oldWardrobe()
            before()
            val finished = try {
                work(swap(stopAt = stops + 1))
                true
            } catch (_: Stopped) {
                false
            }
            if (finished) return stops
            stops++
            swap().finish()
            after(onDisk())
        }
    }

    @Test
    fun `a restore replaces the wardrobe at the next start, and nothing before it`() {
        prepared()
        assertEquals(old, onDisk().filterKeys { "restore_" !in it })

        assertTrue(swap().finish())

        assertEquals(new, onDisk())
        assertFalse("done once", swap().finish())
        assertEquals(new, onDisk())
    }

    @Test
    fun `cut off while it is prepared, the old wardrobe stays or the new one is complete`() {
        val results = mutableSetOf<Map<String, String>>()
        val stops = atEveryStep(
            before = { write("files/restore_temp/left.over", "from a crash") },
            work = {
                it.unpack(ByteArrayInputStream(backup))
                it.commit()
            },
            after = { results += it },
        )
        assertTrue("also stopped at each of the five files, $stops times in all", stops >= 7)
        assertEquals(setOf(old), results)
    }

    @Test
    fun `cut off while it is put in place, the next start completes the new wardrobe`() {
        val stops = atEveryStep(before = ::prepared, work = { it.finish() }) { assertEquals(new, it) }
        assertTrue("stopped $stops times", stops >= 8)
    }

    @Test
    fun `a second restore before the restart takes the place of the first, whole`() {
        val second = zip("closet.db" to "third wardrobe", "images/z.webp" to "z", "prefs/closet_prefs.pb" to "third prefs")
        val third = new - "files/closet_images/b.webp" - "files/closet_images/c.webp" +
            mapOf(
                "databases/closet.db" to "third wardrobe",
                "files/closet_images/z.webp" to "z",
                "files/datastore/closet_prefs.preferences_pb" to "third prefs",
            )
        val results = mutableSetOf<Map<String, String>>()
        atEveryStep(
            before = ::prepared,
            work = {
                it.unpack(ByteArrayInputStream(second))
                it.commit()
            },
            after = { results += it },
        )
        assertEquals("the first one, or neither", setOf(new, old), results)

        prepared()
        swap().run {
            unpack(ByteArrayInputStream(second))
            commit()
        }
        swap().finish()
        assertEquals(third, onDisk())
    }

    @Test
    fun `a canceled restore leaves the old wardrobe`() {
        prepared()
        swap().discard()
        assertFalse(swap().finish())
        assertEquals(old, onDisk())
    }

    @Test
    fun `a backup without photos leaves none`() {
        swap().run {
            unpack(ByteArrayInputStream(zip("closet.db" to "new wardrobe")))
            commit()
            finish()
        }
        assertEquals(emptyList<String>(), onDisk().keys.filter { "closet_images" in it })
    }

    @Test
    fun `an entry can't leave the backup's folder`() {
        assertThrows(IOException::class.java) { swap().unpack(ByteArrayInputStream(zip("../closet_images/a.webp" to "evil"))) }
        assertEquals("old a", File(files, "closet_images/a.webp").readText())
    }

    @Test
    fun `a file in the place of the photos' folder is not committed`() {
        swap().run {
            unpack(ByteArrayInputStream(zip("closet.db" to "new wardrobe", "images" to "a file")))
            assertThrows(IllegalStateException::class.java) { commit() }
        }
        assertFalse(swap().finish())
        assertEquals(old, onDisk())
    }

    // ─── checkBackup ──────────────────────────────────────────────────────────

    private fun check(schemaInFile: Int = 5, appSchema: Int = 5, change: (File) -> Unit = {}) {
        val unpacked = swap().run {
            unpack(ByteArrayInputStream(backup))
            unpacked
        }
        change(unpacked)
        checkBackup(unpacked, Json, appSchema) { schemaInFile }
    }

    @Test
    fun `a complete backup passes, also from an older version`() {
        check()
        check(appSchema = 6)
    }

    @Test
    fun `a backup that lacks something is refused, and the wardrobe isn't touched`() {
        for (missing in listOf("manifest.json", "closet.db", "images/c.webp")) {
            assertThrows(missing, Exception::class.java) { check { File(it, missing).delete() } }
        }
        assertThrows(Exception::class.java) {
            check {
                File(it, "images").run {
                    deleteRecursively()
                    writeText("a file")
                }
            }
        }
        assertThrows(Exception::class.java) { check { File(it, "prefs/ai_prefs.pb").mkdirs() } }
        assertThrows(Exception::class.java) { check(schemaInFile = 6) }
        assertThrows(Exception::class.java) { check(appSchema = 4) }
        assertEquals(old, onDisk().filterKeys { "restore_" !in it })
    }
}
