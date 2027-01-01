package com.closet.platform.gms.wardrobe

import android.content.Context
import android.graphics.Bitmap
import com.closet.features.wardrobe.repository.SubjectSegmenter
import com.google.android.gms.common.api.OptionalModuleApi
import com.google.android.gms.common.moduleinstall.InstallStatusListener
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.android.gms.common.moduleinstall.ModuleInstallStatusUpdate.InstallState
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import java.io.IOException
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Removes the background from clothing item photos using ML Kit Subject Segmentation.
 *
 * Uses the traditional Vision ML API (`play-services-mlkit-subject-segmentation`) which
 * works on all devices via Google Play Services — no AICore or device-capability check
 * required. The ~200 KB model is delivered automatically via Play Services on first use.
 *
 * Input bitmaps are downsampled to a maximum of 1024 px on the longest side before
 * processing. The stored image will be the downsampled + masked PNG; original dimensions
 * are not restored. (Minimum 512×512 is required for accuracy per ML Kit docs.)
 */
class MlKitSubjectSegmenter(private val context: Context) : SubjectSegmenter {

    /** `true` in the full flavor; used by the ViewModel to hide the button in FOSS builds. */
    override val isSupported: Boolean = true

    override suspend fun isModelDownloaded(): Boolean = withContext(Dispatchers.IO) {
        newClient().use { ModuleInstall.getClient(context).areModulesAvailable(it).await().areModulesAvailable() }
    }

    /**
     * Waits until Google Play services has the model, asking for it if it isn't there. Creating a
     * client doesn't do that: the first photos would all fail with "waiting for the module".
     *
     * @throws IOException if it can't be had, or isn't there after [MODEL_WAIT].
     */
    override suspend fun ensureModelDownloaded(): Unit = withContext(Dispatchers.IO) {
        newClient().use { client ->
            withTimeoutOrNull(MODEL_WAIT) { install(client) } ?: throw IOException("The segmentation model took too long")
        }
    }

    private suspend fun install(client: OptionalModuleApi) {
        val modules = ModuleInstall.getClient(context)
        val installed = CompletableDeferred<Unit>()
        val listener = InstallStatusListener { update ->
            when (update.installState) {
                InstallState.STATE_COMPLETED -> installed.complete(Unit)

                // Paused: waiting for a connection, or for Wi-Fi.
                InstallState.STATE_FAILED, InstallState.STATE_CANCELED, InstallState.STATE_DOWNLOAD_PAUSED ->
                    installed.completeExceptionally(IOException("The segmentation model could not be installed: ${update.errorCode}"))
            }
        }
        try {
            val request = ModuleInstallRequest.newBuilder().addApi(client).setListener(listener).build()
            if (!modules.installModules(request).await().areModulesAlreadyInstalled()) installed.await()
        } finally {
            modules.unregisterListener(listener)
        }
    }

    private fun newClient() =
        SubjectSegmentation.getClient(SubjectSegmenterOptions.Builder().enableForegroundConfidenceMask().build())

    /**
     * Removes the background from [bitmap] and returns a new `ARGB_8888` [Bitmap] where
     * each pixel's alpha channel is set from the ML Kit confidence mask (0.0 = background,
     * 1.0 = foreground). Edge pixels receive partial alpha for natural feathering.
     *
     * @throws IllegalStateException if the segmenter returns a null confidence mask.
     */
    override suspend fun removeBackground(bitmap: Bitmap): Bitmap = withContext(Dispatchers.IO) {
        val input = downsample(bitmap)
        val client = newClient()
        try {
            val image = InputImage.fromBitmap(input, 0)
            val result = client.process(image).await()
            val mask = result.foregroundConfidenceMask
                ?: throw IllegalStateException("SubjectSegmenter returned null foregroundConfidenceMask")

            // Apply the per-pixel confidence values as alpha so edge pixels (collar, cuffs,
            // loose fabric) get partial transparency rather than a hard binary cut.
            val out = input.copy(android.graphics.Bitmap.Config.ARGB_8888, true)
            val pixels = IntArray(out.width * out.height)
            out.getPixels(pixels, 0, out.width, 0, 0, out.width, out.height)
            for (i in pixels.indices) {
                val alpha = (mask.get() * 255).toInt().coerceIn(0, 255)
                pixels[i] = (pixels[i] and 0x00FFFFFF) or (alpha shl 24)
            }
            out.setPixels(pixels, 0, out.width, 0, 0, out.width, out.height)
            mask.rewind()
            out
        } finally {
            client.close()
        }
    }

    /** Scales [bitmap] down so its longest side is at most 1024 px. Returns original if already small enough. */
    private fun downsample(bitmap: Bitmap): Bitmap {
        val maxDim = 1024
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= maxDim) return bitmap
        val scale = maxDim.toFloat() / longest
        val w = maxOf(1, (bitmap.width * scale).toInt())
        val h = maxOf(1, (bitmap.height * scale).toInt())
        return Bitmap.createScaledBitmap(bitmap, w, h, true)
    }

    private companion object {
        val MODEL_WAIT = 1.minutes
    }
}
