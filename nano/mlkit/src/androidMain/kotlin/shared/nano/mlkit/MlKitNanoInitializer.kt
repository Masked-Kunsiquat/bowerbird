package shared.nano.mlkit

import co.touchlab.kermit.Logger
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.common.GenAiException
import com.google.mlkit.genai.prompt.GenerativeModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.transform
import shared.nano.NanoInitResult
import shared.nano.NanoInitializer
import shared.nano.NanoSetupProblem
import shared.nano.OnDeviceAiException

/**
 * [NanoInitializer] backed by the ML Kit GenAI Prompt API (Gemini Nano in AICore). `model` gives the
 * app's client; it is asked for on each run, never at construction, so a graph can be built in a test.
 *
 * Sequence:
 *   1. `checkStatus()`; a thrown check ⇒ [NanoInitResult.Failed] (transient, not proof the device lacks Nano)
 *   2. UNAVAILABLE ⇒ [NanoInitResult.NotSupported]
 *   3. AVAILABLE ⇒ [NanoInitResult.Success], with the token limit if the phone can say it
 *   4. DOWNLOADABLE / DOWNLOADING ⇒ [NanoInitResult.Downloading] (0..99) …, then Success or Failed
 *
 * The model download runs in AICore (a system app), so the app needs no network permission for it.
 */
class MlKitNanoInitializer internal constructor(
    private val checkStatus: suspend () -> Int,
    private val download: () -> Flow<DownloadStatus>,
    private val tokenLimit: suspend () -> Int,
) : NanoInitializer {

    constructor(model: () -> GenerativeModel) : this(
        checkStatus = { model().checkStatus() },
        download = { model().download() },
        tokenLimit = { model().getTokenLimit() },
    )

    override fun initNanoFlow(): Flow<NanoInitResult> = flow {
        log.d { "initNanoFlow: checking Nano availability" }
        val status = try {
            checkStatus()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            log.w { "initNanoFlow: checkStatus threw ${e::class.simpleName}" }
            emit(NanoInitResult.Failed(NanoSetupProblem.UNREACHABLE))
            return@flow
        }
        when (status) {
            FeatureStatus.UNAVAILABLE -> {
                log.d { "initNanoFlow: Nano not supported on this device" }
                emit(NanoInitResult.NotSupported)
            }

            FeatureStatus.AVAILABLE -> {
                log.d { "initNanoFlow: Nano already available" }
                emit(ready())
            }

            FeatureStatus.DOWNLOADABLE,
            FeatureStatus.DOWNLOADING,
            -> {
                log.d { "initNanoFlow: starting Nano model download" }
                var totalDownloadBytes = 0L
                // catch() on the download flow, not try around collect: an exception from downstream
                // (the collector) must reach it unchanged (flow exception transparency).
                // download() itself is called upstream too, so a synchronous throw is caught the same way.
                val progress = flow { emitAll(download()) }
                    .transform { step ->
                        when (step) {
                            is DownloadStatus.DownloadStarted -> {
                                totalDownloadBytes = step.bytesToDownload
                                emit(NanoInitResult.Downloading(0))
                            }

                            is DownloadStatus.DownloadProgress -> {
                                val percent = if (totalDownloadBytes > 0L) {
                                    (step.totalBytesDownloaded * 100L / totalDownloadBytes)
                                        .toInt()
                                        .coerceIn(0, 99)
                                } else {
                                    0
                                }
                                emit(NanoInitResult.Downloading(percent))
                            }

                            is DownloadStatus.DownloadCompleted -> {
                                log.d { "initNanoFlow: download complete" }
                                emit(ready())
                            }

                            is DownloadStatus.DownloadFailed -> {
                                log.w { "initNanoFlow: download failed" }
                                emit(NanoInitResult.Failed(NanoSetupProblem.DOWNLOAD_FAILED))
                            }
                        }
                    }
                    .catch { e ->
                        if (e is CancellationException || e !is Exception) throw e
                        log.w { "initNanoFlow: download error ${e::class.simpleName}" }
                        emit(NanoInitResult.Failed(e.toSetUpProblem()))
                    }
                emitAll(progress)
            }

            else -> {
                log.w { "initNanoFlow: unknown feature status $status" }
                emit(NanoInitResult.Failed(NanoSetupProblem.UNREACHABLE))
            }
        }
    }

    /** Ready, with the token limit where ML Kit can report it. */
    private suspend fun ready(): NanoInitResult.Success = NanoInitResult.Success(
        tokenLimit = try {
            tokenLimit()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            log.w { "getTokenLimit failed: ${e::class.simpleName}" }
            null
        },
    )

    private companion object {
        /** Fixed copy only: never the SDK's exception text. */
        fun Throwable.toSetUpProblem(): NanoSetupProblem = when ((this as? GenAiException)?.let { mapGenAiErrorCode(it.errorCode) }) {
            OnDeviceAiException.Reason.NOT_AVAILABLE -> NanoSetupProblem.NOT_AVAILABLE
            OnDeviceAiException.Reason.NEEDS_UPDATE -> NanoSetupProblem.NEEDS_UPDATE
            OnDeviceAiException.Reason.BUSY -> NanoSetupProblem.BUSY
            OnDeviceAiException.Reason.QUOTA_EXCEEDED -> NanoSetupProblem.QUOTA_EXCEEDED
            else -> NanoSetupProblem.DOWNLOAD_FAILED
        }

        val log = Logger.withTag("MlKitNanoInitializer")
    }
}
