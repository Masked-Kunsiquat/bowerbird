package shared.nano.lab

import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LabRoundTest {
    @get:Rule val folder = TemporaryFolder()

    /** Answers each case with its own text, unless [answer] does something else. */
    private class Echo(private val answer: suspend (String) -> String = { it }) : LabTask {
        override val name = "echo"

        override suspend fun prepare() = Unit

        override fun requests(round: JsonObject, case: JsonObject) = listOf(
            LabRequest("whole") { buildJsonObject { put("said", answer(case.getValue("text").jsonPrimitive.content)) } },
        )
    }

    private fun round(task: String = "echo") = File(folder.root, "r1.json").writeText(
        """{"task": "$task", "cases": [{"id": "a", "text": "one"}, {"id": "b", "text": "two"}]}""",
    )

    private fun rows() = File(folder.root, "r1.results.jsonl").readLines().map { Json.parseToJsonElement(it).jsonObject }

    private fun JsonObject.text(key: String) = get(key)?.jsonPrimitive?.content

    @Test
    fun `every answer is kept, and the last line says it is done`() = runTest {
        round()
        LabRound(folder.root, listOf(Echo())).run("r1") {}
        assertEquals(listOf(null to null, "a" to "one", "b" to "two", null to null), rows().map { it.text("case") to it.text("said") })
        assertEquals("done", rows().last().text("end"))
        assertEquals("2", rows().last().text("requests"))
    }

    @Test
    fun `a busy model is asked again`() = runTest {
        round()
        var calls = 0
        LabRound(folder.root, listOf(Echo { if (calls++ < 3) throw IOException("busy") else it })).run("r1") {}
        assertEquals("one", rows()[1].text("said"))
        assertEquals("0", rows().last().text("errors"))
    }

    @Test
    fun `a mistake in the round is not asked again`() = runTest {
        round()
        var calls = 0
        LabRound(
            folder.root,
            listOf(
                Echo {
                    calls++
                    error("no")
                },
            ),
        ).run("r1") {}
        assertEquals("one call for each of the two requests", 2, calls)
    }

    @Test
    fun `a request that never works is written down, and the round goes on`() = runTest {
        round()
        LabRound(folder.root, listOf(Echo { if (it == "one") error("no") else it })).run("r1") {}
        assertEquals("IllegalStateException: no", rows()[1].text("error"))
        assertEquals("two", rows()[2].text("said"))
        assertEquals("1", rows().last().text("errors"))
    }

    @Test
    fun `whoever waits for the end is never left waiting`() = runTest {
        round(task = "unknown")
        failsWith<IllegalStateException> { LabRound(folder.root, listOf(Echo())).run("r1") {} }
        assertEquals("failed", rows().last().text("end"))

        round()
        failsWith<CancellationException> { LabRound(folder.root, listOf(Echo { throw CancellationException("left") })).run("r1") {} }
        assertEquals("stopped", rows().last().text("end"))
    }

    @Test
    fun `a round's name can't leave its folder`() = runTest {
        failsWith<IllegalArgumentException> { LabRound(folder.root, listOf(Echo())).run("../r1") {} }
    }

    @Test
    fun `questions are asked five at a time, in their order`() {
        val asked = (1..6).joinToString { """["q$it", "?", "yes", "no"]""" }
        val groups = DecideTask.questions(Json.parseToJsonElement("""{"questions": [$asked]}""").jsonObject)
        assertEquals(listOf(listOf("q1", "q2", "q3", "q4", "q5"), listOf("q6")), groups.map { g -> g.map { it[0] } })
    }

    private suspend inline fun <reified E : Exception> failsWith(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            if (e is E) return
            throw e
        }
        fail("expected ${E::class.simpleName}")
    }
}
