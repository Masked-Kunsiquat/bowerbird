package com.closet.tools.demobackup

import androidx.room.useReaderConnection
import com.closet.core.data.getDatabaseBuilder
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.util.zip.ZipFile
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

private const val DRESSES = "Dresses & Jumpsuits"

class ClosetTest {

    private val closets = Closet.byName.values
    private val today = LocalDate.of(2026, 12, 27)
    private val work: File = Files.createTempDirectory("closet-test").toFile()

    @AfterTest
    fun cleanUp() {
        work.deleteRecursively()
    }

    @Test
    fun everyPieceIsItsOwn() = closets.forEach { closet ->
        val byKey = closet.pieces.associateBy { it.key }
        assertEquals(closet.pieces.size, byKey.size)
        assertEquals(closet.pieces.size, closet.pieces.map { it.photoId }.toSet().size)
        assertEquals(closet.pieces.size, closet.pieces.map { it.name }.toSet().size)
        assertTrue(byKey.keys.containsAll(closet.dirty))
    }

    @Test
    fun everyOutfitFitsItsDayAndItsSeasons() = closets.forEach { closet ->
        val byKey = closet.pieces.associateBy { it.key }
        for (outfit in closet.outfits) {
            val pieces = outfit.pieces.map { byKey[it] ?: error("${outfit.name}: no piece $it") }
            for (piece in pieces) {
                assertTrue(piece.occasions.any { it in outfit.day.occasions }, "${outfit.name}: ${piece.name} is not for ${outfit.day}")
                val missing = if ("All Season" in piece.seasons) emptySet() else outfit.seasons - piece.seasons
                assertTrue(missing.isEmpty(), "${outfit.name}: ${piece.name} is not for $missing")
            }
            val dresses = pieces.count { it.category == DRESSES }
            assertTrue(dresses == 1 || pieces.any { it.category == "Tops" }, "${outfit.name} has no top or dress")
            val bottoms = pieces.count { it.category == "Bottoms" || it.subcategory == "Athletic Shorts" }
            assertEquals(1, dresses + bottoms, "${outfit.name}: bottoms or dress")
            val shoes = pieces.count { it.category == "Footwear" }
            assertEquals(if (outfit.day == Closet.Day.HOME) 0 else 1, shoes, "${outfit.name}: shoes")
        }
    }

    @Test
    fun everyOccasionHasSomethingToWearAndShoes() = closets.forEach { closet ->
        for (occasion in Closet.Day.entries.flatMap { it.occasions }) {
            val categories = closet.pieces.filter { occasion in it.occasions }.map { it.category }.toSet()
            assertTrue(DRESSES in categories || categories.containsAll(listOf("Tops", "Bottoms")), "no clothes for $occasion")
            assertTrue("Footwear" in categories, "no shoes for $occasion")
        }
    }

    @Test
    fun wearsFollowTheSeasonAndNeverDoubleTheOutfitOfTheDay() = closets.forEach { closet ->
        val wears = closet.wears(today, 365, 42)
        assertEquals(wears, closet.wears(today, 365, 42))
        assertTrue(wears.size > 200, "only ${wears.size} wears")
        assertTrue(wears.all { Closet.seasonOf(it.date) in it.outfit.seasons })
        assertTrue(wears.all { it.date <= today })
        assertTrue(wears.filter { it.ootd }.groupBy { it.date }.values.all { it.size == 1 })
        for ((name, worn) in wears.groupBy { it.outfit.name }) {
            val gap = if (worn.first().outfit.day == Closet.Day.TRIP) 2L else 5L
            assertTrue(worn.zipWithNext().all { (a, b) -> a.date.plusDays(gap) <= b.date }, "$name again within $gap days")
        }
        assertEquals((10..16).toList(), wears.filter { it.outfit.day == Closet.Day.TRIP }.map { it.date.dayOfMonth })
        assertEquals(closet.outfits.map { it.day }.toSet(), wears.map { it.outfit.day }.toSet())
    }

    @Test
    fun theMensClosetBecomesABackup() = becomesABackup(MensCloset, "Charcoal suit jacket", setOf("Formal", "Work/Business", "Special Occasion"))

    @Test
    fun theWomensClosetBecomesABackup() = becomesABackup(WomensCloset, "Black shift dress", setOf("Work/Business", "Date Night"))

    /** The whole closet through the real database: a name that isn't seeded fails here. */
    private fun becomesABackup(closet: Closet, name: String, occasions: Set<String>) {
        val dataset = File(work, "dataset").also { File(it, "images").mkdirs() }
        for (piece in closet.pieces) {
            ImageIO.write(BufferedImage(6, 8, BufferedImage.TYPE_INT_RGB), "jpg", File(dataset, "images/${piece.photoId}.jpg"))
        }
        val out = File(work, "closet.hangr")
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
                val piece = room.clothingDao().getAllClothingItemDetails().first().single { it.item.name == name }
                assertEquals(occasions, piece.occasions.map { it.name }.toSet())
                val logs = room.useReaderConnection { c ->
                    c.usePrepared("SELECT COUNT(*) FROM outfit_logs") {
                        it.step()
                        it.getLong(0)
                    }
                }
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
            runBlocking { DemoBackup.buildCloset(MensCloset, empty, File(work, "x.hangr"), BackupOptions(today = today)) }
        }
        assertTrue("37802" in error.message.orEmpty())
    }
}
