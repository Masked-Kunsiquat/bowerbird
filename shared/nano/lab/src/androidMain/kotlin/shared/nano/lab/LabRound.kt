package shared.nano.lab

import com.google.mlkit.genai.common.GenAiException
import java.io.File
import java.io.Writer
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * Runs a whole round by itself: `<name>.json` from [folder], every raw answer to `<name>.results.jsonl`
 * beside it, one JSON object a line. The last line always has an "end", so the computer knows when to
 * stop waiting. It judges nothing: that happens on the computer. Invented examples only.
 */
class LabRound(private val folder: File, private val tasks: List<LabTask>) {

    suspend fun run(name: String, progress: (String) -> Unit): String {
        require(ROUND_NAME.matches(name)) { "bad round name" }
        var requests = 0
        var errors = 0
        val start = TimeSource.Monotonic.markNow()
        fun end(how: String, more: JsonObjectBuilder.() -> Unit = {}) = buildJsonObject {
            put("end", how)
            put("requests", requests)
            put("errors", errors)
            put("total_ms", start.elapsedNow().inWholeMilliseconds)
            more()
        }
        File(folder, "$name.results.jsonl").bufferedWriter().use { out ->
            try {
                val round = Json.parseToJsonElement(File(folder, "$name.json").readText()).jsonObject
                val wanted = round["task"]?.jsonPrimitive?.content ?: "decide"
                val task = tasks.firstOrNull { it.name == wanted } ?: error("this app has no task \"$wanted\"")
                val cases = round.getValue("cases").jsonArray.map { it.jsonObject }
                task.prepare()
                out.row(buildJsonObject { put("warmup_ms", start.elapsedNow().inWholeMilliseconds) })
                cases.forEachIndexed { i, case ->
                    val id = case.getValue("id").jsonPrimitive.content
                    for (request in task.requests(round, case)) {
                        requests++
                        if (!ask(out, id, request)) errors++
                    }
                    if (i % 5 == 0) progress("${i + 1} of ${cases.size}, $errors errors")
                }
                out.row(end("done"))
            } catch (e: CancellationException) {
                out.row(end("stopped"))
                throw e
            } catch (e: Exception) {
                out.row(end("failed") { put("error", e.describe()) })
                throw e
            }
        }
        return "Finished: $requests requests, $errors errors, ${start.elapsedNow().inWholeSeconds} s"
    }

    /**
     * One request, tried again after each of [WAITS_MS]: Nano answers "busy" to an app that has asked a
     * lot in a short time, and that can take a minute to pass. A mistake in the round or the app
     * (`error()`, `require()`) stays one, so it isn't tried again. False if there was no answer.
     */
    private suspend fun ask(out: Writer, id: String, request: LabRequest): Boolean {
        var failure = ""
        for (wait in WAITS_MS) {
            delay(wait)
            try {
                val begun = TimeSource.Monotonic.markNow()
                val answer = request.run()
                out.row(
                    buildJsonObject {
                        put("case", id)
                        put("unit", request.unit)
                        put("ms", begun.elapsedNow().inWholeMilliseconds)
                        answer.forEach { (key, value) -> put(key, value) }
                    },
                )
                return true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failure = e.describe()
                if (e is IllegalStateException || e is IllegalArgumentException) break
            }
        }
        out.row(
            buildJsonObject {
                put("case", id)
                put("unit", request.unit)
                put("error", failure)
            },
        )
        return false
    }

    /** Written out at once: an answer is safe even if the app is stopped during the next one. */
    private fun Writer.row(line: JsonObject) {
        write(line.toString())
        write("\n")
        flush()
    }

    private fun Exception.describe(): String =
        if (this is GenAiException) "GenAiException($errorCode)" else "${this::class.simpleName}: ${message.orEmpty()}"

    private companion object {
        val ROUND_NAME = Regex("[A-Za-z0-9_-]{1,40}")
        val WAITS_MS = listOf(0L, 1_000L, 5_000L, 20_000L, 40_000L)
    }
}
