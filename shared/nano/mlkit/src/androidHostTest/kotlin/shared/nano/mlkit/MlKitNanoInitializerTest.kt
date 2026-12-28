package shared.nano.mlkit

import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.common.GenAiException
import com.google.mlkit.genai.common.GenAiException.ErrorCode
import com.google.mlkit.genai.prompt.GenerativeModel
import java.lang.reflect.Proxy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import shared.nano.NanoInitResult
import shared.nano.NanoInitResult.Downloading
import shared.nano.NanoInitResult.Failed
import shared.nano.NanoInitResult.NotSupported
import shared.nano.NanoInitResult.Success
import shared.nano.NanoSetupProblem

class MlKitNanoInitializerTest {

    /** Google's model, of which only the three calls the setup makes answer. */
    private fun setup(
        status: () -> Int = { FeatureStatus.AVAILABLE },
        download: () -> Flow<DownloadStatus> = { error("no download expected") },
        tokenLimit: () -> Int = { 4096 },
    ): MlKitNanoInitializer {
        val model = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(GenerativeModel::class.java)) { _, method, _ ->
            when (method.name) {
                "checkStatus" -> status()
                "download" -> download()
                "getTokenLimit" -> tokenLimit()
                else -> error("unexpected call: ${method.name}")
            }
        } as GenerativeModel
        return MlKitNanoInitializer { model }
    }

    private fun downloading(download: () -> Flow<DownloadStatus>) = setup(status = { FeatureStatus.DOWNLOADABLE }, download = download)

    private suspend fun MlKitNanoInitializer.results(): List<NanoInitResult> = initNanoFlow().toList()

    @Test
    fun `Google's model is asked for when the setup runs, not when the app is put together`() = runTest {
        var asked = 0
        val nano = MlKitNanoInitializer {
            asked++
            error("no model")
        }
        val run = nano.initNanoFlow()
        assertEquals(0, asked)
        assertEquals(listOf(Failed(NanoSetupProblem.UNREACHABLE)), run.toList())
        assertEquals(1, asked)
    }

    @Test
    fun `a phone that has the model is ready, with its token limit`() = runTest {
        assertEquals(listOf(Success(4096)), setup().results())
    }

    @Test
    fun `a phone that cannot say its token limit is ready all the same`() = runTest {
        assertEquals(listOf(Success(null)), setup(tokenLimit = { throw IllegalStateException("x") }).results())
    }

    @Test
    fun `a phone without Nano is not supported`() = runTest {
        assertEquals(listOf(NotSupported), setup(status = { FeatureStatus.UNAVAILABLE }).results())
    }

    @Test
    fun `a failed or unknown status is a problem to retry, never an unsupported phone`() = runTest {
        val unreachable = listOf(Failed(NanoSetupProblem.UNREACHABLE))
        assertEquals(unreachable, setup(status = { throw IllegalStateException("x") }).results())
        assertEquals(unreachable, setup(status = { 99 }).results())
    }

    @Test
    fun `a download reports its progress and ends ready`() = runTest {
        val steps = flowOf(
            DownloadStatus.DownloadStarted(200),
            DownloadStatus.DownloadProgress(50),
            DownloadStatus.DownloadProgress(200),
            DownloadStatus.DownloadCompleted,
        )
        assertEquals(listOf(Downloading(0), Downloading(25), Downloading(99), Success(4096)), downloading { steps }.results())
    }

    @Test
    fun `a download already running, whose size is unknown, stays at 0`() = runTest {
        val steps = flowOf(DownloadStatus.DownloadProgress(50), DownloadStatus.DownloadCompleted)
        val nano = setup(status = { FeatureStatus.DOWNLOADING }, download = { steps })
        assertEquals(listOf(Downloading(0), Success(4096)), nano.results())
    }

    @Test
    fun `a failed download says so`() = runTest {
        val steps = flowOf(DownloadStatus.DownloadFailed(GenAiException("x", null, ErrorCode.BUSY)))
        assertEquals(listOf(Failed(NanoSetupProblem.DOWNLOAD_FAILED)), downloading { steps }.results())
    }

    @Test
    fun `a download that throws says why where Google gave a reason`() = runTest {
        val expected = mapOf(
            ErrorCode.NOT_AVAILABLE to NanoSetupProblem.NOT_AVAILABLE,
            ErrorCode.NEEDS_SYSTEM_UPDATE to NanoSetupProblem.NEEDS_UPDATE,
            ErrorCode.BUSY to NanoSetupProblem.BUSY,
            ErrorCode.PER_APP_BATTERY_USE_QUOTA_EXCEEDED to NanoSetupProblem.QUOTA_EXCEEDED,
            ErrorCode.REQUEST_TOO_LARGE to NanoSetupProblem.DOWNLOAD_FAILED,
        )
        expected.forEach { (code, problem) ->
            assertEquals("code $code", listOf(Failed(problem)), downloading { flow { throw GenAiException("x", null, code) } }.results())
        }
        // Thrown by the call itself, before there is a flow.
        assertEquals(listOf(Failed(NanoSetupProblem.DOWNLOAD_FAILED)), downloading { throw IllegalStateException("x") }.results())
    }

    @Test
    fun `stopping the setup is never a failure`() = runTest {
        val stopped: List<MlKitNanoInitializer> = listOf(
            setup(status = { throw CancellationException("x") }),
            setup(tokenLimit = { throw CancellationException("x") }),
            downloading { flow { throw CancellationException("x") } },
            downloading { throw CancellationException("x") },
        )
        stopped.forEach { nano ->
            val seen = mutableListOf<NanoInitResult>()
            try {
                nano.initNanoFlow().collect { seen += it }
                fail("the cancellation was swallowed")
            } catch (_: CancellationException) {
                assertTrue(seen.toString(), seen.isEmpty())
            }
        }
    }

    @Test
    fun `an error in whoever listens reaches them, and is no failed download`() = runTest {
        val seen = mutableListOf<NanoInitResult>()
        try {
            downloading { flowOf(DownloadStatus.DownloadStarted(1)) }.initNanoFlow().collect {
                seen += it
                throw IllegalStateException("the screen's own")
            }
            fail("the listener's error was swallowed")
        } catch (e: IllegalStateException) {
            assertEquals("the screen's own", e.message)
        }
        assertEquals(listOf(Downloading(0)), seen)
    }
}
