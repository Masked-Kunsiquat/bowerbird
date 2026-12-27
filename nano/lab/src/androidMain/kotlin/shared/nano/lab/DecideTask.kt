package shared.nano.lab

import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.decision.BooleanResult
import com.google.mlkit.genai.decision.DecisionMaker
import com.google.mlkit.genai.decision.DecisionMaking
import com.google.mlkit.genai.decision.booleanQuestion
import com.google.mlkit.genai.decision.choiceQuestion
import com.google.mlkit.genai.decision.decisionRequest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * Yes/no questions with a probability each, from ML Kit's Decisions API (alpha; Gemini Nano v4 phones).
 * A round's "questions" are `[id, question, what yes means, what no means]`, asked five to a request.
 * Its "choices" are `{"id", "question", "options": [[label, what it means]]}`, each a request of its own;
 * an option's probability is kept as `id:label`.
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
        return yesNo(round, text) + choices(round, text)
    }

    private fun yesNo(round: JsonObject, text: String) = questions(round).map { asked ->
        LabRequest("whole") {
            val answers = client.decide(
                decisionRequest(text) { for (q in asked) booleanQuestion(q[0], q[1], q[2], q[3], 0.5f) },
            ).results.filterIsInstance<BooleanResult>()
            buildJsonObject {
                putJsonObject("p") { answers.forEach { put(it.questionId, it.probabilityTrue.toDouble()) } }
            }
        }
    }

    private fun choices(round: JsonObject, text: String) = round["choices"]?.jsonArray.orEmpty().map { it.jsonObject }.map { asked ->
        val id = asked.getValue("id").jsonPrimitive.content
        val options = asked.getValue("options").jsonArray.map { option -> option.jsonArray.map { it.jsonPrimitive.content } }
        LabRequest("whole") {
            val answer = choose(text, asked.getValue("question").jsonPrimitive.content, options)
            buildJsonObject {
                putJsonObject("p") { answer.forEach { (label, p) -> put("$id:$label", p) } }
            }
        }
    }

    /** One "choices" question about [text], for an app's own task: the probability of each of [options]' labels. */
    suspend fun choose(text: String, question: String, options: List<List<String>>): Map<String, Double> {
        val answer = client.decide(
            decisionRequest(text) { choiceQuestion(CHOICE, question) { for ((label, meaning) in options) option(label, meaning) } },
        ).choiceResult(CHOICE) ?: error("no answer to: $question")
        return answer.probabilities.mapValues { it.value.toDouble() }
    }

    internal companion object {
        private const val PER_REQUEST = 5
        private const val CHOICE = "choice"

        /** The round's questions, in the groups they are asked in. */
        fun questions(round: JsonObject): List<List<List<String>>> = round["questions"]?.jsonArray.orEmpty().map { question ->
            question.jsonArray.map { it.jsonPrimitive.content }.also { require(it.size == 4) { "a question has four parts" } }
        }.chunked(PER_REQUEST)
    }
}
