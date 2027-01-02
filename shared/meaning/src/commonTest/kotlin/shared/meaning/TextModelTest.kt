package shared.meaning

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class TextModelTest {
    private class Source : TextModelSource {
        var opened = 0
        var closed = 0
        override val id = "fake"

        override suspend fun open() = object : TextModel {
            init {
                opened++
            }

            override suspend fun read(text: String) = floatArrayOf(1f)

            override fun close() {
                closed++
            }
        }
    }

    @Test fun numbersComeBackAsTheyWere() {
        val numbers = FloatArray(MEANING_SIZE) { (it - 190) / 7f }
        assertContentEquals(numbers, fromBytes(toBytes(numbers)))
        assertNull(fromBytes(ByteArray(3)))
    }

    @Test fun twoUsersShareOneModelAndTheLastOneClosesIt() = runTest {
        val source = Source()
        val model = SharedTextModel(source)
        val first = CompletableDeferred<Unit>()
        val job = launch { model.use { first.await() } }
        runCurrent()
        model.use { assertEquals(1, source.opened) }
        assertEquals(0, source.closed)
        first.complete(Unit)
        job.join()
        assertEquals(1 to 1, source.opened to source.closed)
        model.use { }
        assertEquals(2 to 2, source.opened to source.closed)
    }

    @Test fun itIsClosedAfterAFailureAndWhenItsUserLeaves() = runTest {
        val source = Source()
        val model = SharedTextModel(source)
        assertFailsWith<IllegalStateException> { model.use { error("no") } }
        assertEquals(1, source.closed)
        val job = launch { model.use { awaitCancellation() } }
        runCurrent()
        job.cancel()
        job.join()
        assertEquals(2, source.closed)
    }
}
