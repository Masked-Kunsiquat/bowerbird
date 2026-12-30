package com.closet.core.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.closet.core.data.repository.StorageRepository
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Phones store an upright photo sideways and say so in a tag (EXIF orientation). Saving re-encodes
 * the picture without the tag, so the pixels have to be turned first.
 */
@RunWith(AndroidJUnit4::class)
class SaveImageOrientationTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val storage = StorageRepository(context)
    private val source = File(context.cacheDir, "orientation_test.jpg")
    private val saved = mutableListOf<String>()

    @After
    fun tearDown() {
        source.delete()
        saved.forEach { storage.getFile(it).delete() }
    }

    /** The corners of a picture, clockwise from the top left. */
    private enum class Corner(val color: Int) { RED(Color.RED), GREEN(Color.GREEN), YELLOW(Color.YELLOW), BLUE(Color.BLUE) }

    /** 160x80, red and green on top, blue and yellow below, tagged with [orientation] (null: no tag). */
    private fun write(orientation: Int?, width: Int = 160, height: Int = 80) {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(width * height) { i ->
            val left = i % width < width / 2
            val top = i / width < height / 2
            (
                if (top) {
                    if (left) Corner.RED else Corner.GREEN
                } else {
                    if (left) Corner.BLUE else Corner.YELLOW
                }
                ).color
        }
        bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
        source.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 100, it) }
        bitmap.recycle()
        if (orientation != null) {
            ExifInterface(source).apply {
                setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
                saveAttributes()
            }
        }
    }

    private fun save(): Bitmap {
        val name = runBlocking { storage.saveImage(Uri.fromFile(source)) }
        saved += name
        return BitmapFactory.decodeFile(storage.getFile(name).absolutePath).also { assertNotNull(it) }
    }

    private fun Bitmap.corners(): String {
        val at = listOf(width / 4 to height / 4, width * 3 / 4 to height / 4, width * 3 / 4 to height * 3 / 4, width / 4 to height * 3 / 4)
        return at.joinToString(" ") { (x, y) ->
            val p = getPixel(x, y)
            fun far(c: Int) = listOf(Color.red(p) - Color.red(c), Color.green(p) - Color.green(c), Color.blue(p) - Color.blue(c)).sumOf { it * it }
            Corner.entries.minBy { far(it.color) }.name
        }
    }

    @Test
    fun everyOrientationIsSavedUpright() {
        // What a viewer that honors the tag shows, clockwise from the top left (EXIF 2.32, orientation).
        val upright = mapOf(
            null to "RED GREEN YELLOW BLUE",
            ExifInterface.ORIENTATION_UNDEFINED to "RED GREEN YELLOW BLUE",
            ExifInterface.ORIENTATION_NORMAL to "RED GREEN YELLOW BLUE",
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL to "GREEN RED BLUE YELLOW",
            ExifInterface.ORIENTATION_ROTATE_180 to "YELLOW BLUE RED GREEN",
            ExifInterface.ORIENTATION_FLIP_VERTICAL to "BLUE YELLOW GREEN RED",
            ExifInterface.ORIENTATION_TRANSPOSE to "RED BLUE YELLOW GREEN",
            ExifInterface.ORIENTATION_ROTATE_90 to "BLUE RED GREEN YELLOW",
            ExifInterface.ORIENTATION_TRANSVERSE to "YELLOW GREEN RED BLUE",
            ExifInterface.ORIENTATION_ROTATE_270 to "GREEN YELLOW BLUE RED",
        )
        val actual = upright.mapValues { (orientation, _) ->
            write(orientation)
            save().let { bitmap -> bitmap.corners().also { bitmap.recycle() } }
        }
        assertEquals(upright, actual)
    }

    @Test
    fun aTurnedPhotoSwapsItsSidesAndKeepsTheSizeLimit() {
        write(ExifInterface.ORIENTATION_ROTATE_90, width = 3000, height = 2000)
        val bitmap = save()
        assertEquals("BLUE RED GREEN YELLOW", bitmap.corners())
        assertEquals(2f / 3f, bitmap.width.toFloat() / bitmap.height, 0.01f)
        assertEquals(StorageRepository.MAX_DIMENSION, bitmap.height)
        bitmap.recycle()
    }

    @Test
    fun theSavedFileCarriesNoRotationOfItsOwn() {
        write(ExifInterface.ORIENTATION_ROTATE_90)
        save().recycle()
        val left = ExifInterface(storage.getFile(saved.last())).rotationDegrees
        assertEquals(0, left)
    }
}
