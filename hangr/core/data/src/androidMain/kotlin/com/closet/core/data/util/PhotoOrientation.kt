package com.closet.core.data.util

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.IOException

/**
 * Cameras store a photo as the sensor saw it and note in a tag (EXIF orientation) how to turn it.
 * [BitmapFactory][android.graphics.BitmapFactory] ignores the tag and [Bitmap.compress] drops it, so
 * whoever re-encodes a photo has to turn the pixels.
 */
internal object PhotoOrientation {

    /** The tag of the photo in [file]; normal when it has none or can't be read. */
    fun read(file: File): Int = try {
        ExifInterface(file).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    } catch (_: IOException) {
        ExifInterface.ORIENTATION_NORMAL
    }

    /**
     * [bitmap] turned upright for a photo tagged [orientation]. Returns [bitmap] itself when it already
     * is; otherwise a new one, and [bitmap] is recycled,
     * also when turning it fails.
     */
    fun upright(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)

            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)

            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)

            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }

            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)

            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }

            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)

            else -> return bitmap
        }
        val turned = try {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        } catch (e: Throwable) {
            bitmap.recycle() // too little memory for a second copy: at least free this one
            throw e
        }
        if (turned !== bitmap) bitmap.recycle()
        return turned
    }
}
