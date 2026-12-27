package shared.nano.lab

import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.decision.BooleanResult
import com.google.mlkit.genai.decision.DecisionMaker
import com.google.mlkit.genai.decision.DecisionMaking
import com.google.mlkit.genai.decision.booleanQuestion
import com.google.mlkit.genai.decision.decisionRequest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * Yes/no questions with a probability each, from ML Kit's Decisions API (alpha; Gemini Nano v4 phones).
 * A round's "questions" are `[id, question, what yes means, what no means]`, asked five to a request.
 */
class DecideTask : LabTask {
    override val name = "decide"

    private val client: DecisionMaker by lazy { DecisionMaking.getClient() }

    override suspend fun prepare() {
        val status = client.checkStatus()
        check(status == FeatureStatus.AVAILABLE) { "the model is not available (status $status)" }
        client.warmup()
    }

    override fun requests(round: JsonObject, case: JsonObject): List<LabRequest> {
        val text = case.getValue("text").jsonPrimitive.content
        return questions(round).map { asked ->
            LabRequest("whole") {
                val answers = client.decide(
                    decisionRequest(text) { for (q in asked) booleanQuestion(q[0], q[1], q[2], q[3], 0.5f) },
                ).results.filterIsInstance<BooleanResult>()
                buildJsonObject {
                    putJsonObject("p") { answers.forEach { put(it.questionId, it.probabilityTrue.toDouble()) } }
                }
            }
        }
    }

    internal companion object {
        private const val PER_REQUEST = 5

        /** The round's questions, in the groups they are asked in. */
        fun questions(round: JsonObject): List<List<List<String>>> = round.getValue("questions").jsonArray.map { question ->
            question.jsonArray.map { it.jsonPrimitive.content }.also { require(it.size == 4) { "a question has four parts" } }
        }.chunked(PER_REQUEST)
    }
}
