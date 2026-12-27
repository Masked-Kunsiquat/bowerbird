package com.closet.tools.demobackup

import androidx.room.useReaderConnection
import com.closet.core.data.getDatabaseBuilder
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.util.zip.ZipFile
import javax.imageio.ImageIO
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ClosetTest {

    private val closet = MensCloset
    private val byKey = closet.pieces.associateBy { it.key }
    private val today = LocalDate.of(2026, 12, 27)
    private val work: File = Files.createTempDirectory("closet-test").toFile()

    @AfterTest
    fun cleanUp() {
        work.deleteRecursively()
    }

    @Test
    fun everyPieceIsItsOwn() {
        assertEquals(closet.pieces.size, byKey.size)
        assertEquals(closet.pieces.size, closet.pieces.map { it.photoId }.toSet().size)
        assertEquals(closet.pieces.size, closet.pieces.map { it.name }.toSet().size)
        assertTrue(byKey.keys.containsAll(closet.dirty))
    }

    @Test
    fun everyOutfitFitsItsDayAndItsSeasons() {
        for (outfit in closet.outfits) {
            val pieces = outfit.pieces.map { byKey[it] ?: error("${outfit.name}: no piece $it") }
            for (piece in pieces) {
                assertTrue(piece.occasions.any { it in outfit.day.occasions }, "${outfit.name}: ${piece.name} is not for ${outfit.day}")
                val missing = if ("All Season" in piece.seasons) emptySet() else outfit.seasons - piece.seasons
                assertTrue(missing.isEmpty(), "${outfit.name}: ${piece.name} is not for $missing")
            }
            assertTrue(pieces.any { it.category == "Tops" }, "${outfit.name} has no top")
            assertEquals(1, pieces.count { it.category == "Bottoms" || it.subcategory == "Athletic Shorts" }, "${outfit.name}: bottoms")
            val shoes = pieces.count { it.category == "Footwear" }
            assertEquals(if (outfit.day == Closet.Day.HOME) 0 else 1, shoes, "${outfit.name}: shoes")
        }
    }

    @Test
    fun everyOccasionHasATopABottomAndShoes() {
        for (occasion in Closet.Day.entries.flatMap { it.occasions }) {
            for (category in listOf("Tops", "Bottoms", "Footwear")) {
                assertTrue(closet.pieces.any { it.category == category && occasion in it.occasions }, "no $category for $occasion")
            }
        }
    }

    @Test
    fun wearsFollowTheSeasonAndNeverDoubleTheOutfitOfTheDay() {
        val wears = closet.wears(today, 365, 42)
        assertEquals(wears, closet.wears(today, 365, 42))
        assertTrue(wears.size > 200, "only ${wears.size} wears")
        assertTrue(wears.all { Closet.seasonOf(it.date) in it.outfit.seasons })
        assertTrue(wears.all { it.date <= today })
        assertTrue(wears.filter { it.ootd }.groupBy { it.date }.values.all { it.size == 1 })
        for ((name, worn) in wears.groupBy { it.outfit.name }) {
            assertTrue(worn.zipWithNext().all { (a, b) -> a.date.plusDays(5) <= b.date }, "$name twice in five days")
        }
        assertEquals(closet.outfits.map { it.day }.toSet(), wears.map { it.outfit.day }.toSet())
    }

    /** The whole closet through the real database: a name that isn't seeded fails here. */
    @Test
    fun theClosetBecomesABackup() {
        val dataset = File(work, "dataset").also { File(it, "images").mkdirs() }
        for (piece in closet.pieces) {
            ImageIO.write(BufferedImage(6, 8, BufferedImage.TYPE_INT_RGB), "jpg", File(dataset, "images/${piece.photoId}.jpg"))
        }
        val out = File(work, "mens.hangr")
        val summary = runBlocking { DemoBackup.buildCloset(closet, dataset, out, BackupOptions(today = today)) }
        assertEquals(closet.pieces.size, summary.sampled)
        assertEquals(closet.outfits.size, summary.outfits)

        val db = File(work, "closet.db")
        ZipFile(out).use { zip ->
            assertEquals(closet.pieces.size, zip.entries().asSequence().count { it.name.startsWith("images/") })
            zip.getInputStream(zip.getEntry("closet.db")).use { input -> db.outputStream().use { input.copyTo(it) } }
        }
        val room = getDatabaseBuilder(db).build()
        try {
            runBlocking {
                val suit = room.clothingDao().getAllClothingItemDetails().first().single { it.item.name == "Charcoal suit jacket" }
                assertEquals(setOf("Formal", "Work/Business", "Special Occasion"), suit.occasions.map { it.name }.toSet())
                val logs = room.useReaderConnection { c -> c.usePrepared("SELECT COUNT(*) FROM outfit_logs") { it.step(); it.getLong(0) } }
                assertEquals(summary.logs.toLong(), logs)
            }
        } finally {
            room.close()
        }
    }

    @Test
    fun aMissingPhotoIsNamed() {
        val empty = File(work, "empty").also { it.mkdirs() }
        val error = assertFailsWith<IllegalArgumentException> {
            runBlocking { DemoBackup.buildCloset(closet, empty, File(work, "x.hangr"), BackupOptions(today = today)) }
        }
        assertTrue("37802" in error.message.orEmpty())
    }
}
