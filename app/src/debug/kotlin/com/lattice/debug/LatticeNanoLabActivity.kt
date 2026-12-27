package com.lattice.debug

import com.google.mlkit.genai.common.FeatureStatus
import com.lattice.ai.MlKitDetailSuggester
import com.lattice.ai.NanoModel
import com.lattice.core.ai.GIFT_IDEA
import com.lattice.core.ai.MAX_SENTENCES
import com.lattice.core.ai.SuggestionRequest
import com.lattice.core.ai.ground
import com.lattice.core.ai.splitSentences
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import shared.nano.lab.DecideTask
import shared.nano.lab.LabRequest
import shared.nano.lab.LabTask
import shared.nano.lab.NanoLabActivity

/** Lattice's Nano lab: the yes/no questions, and "Find details" as the app runs it. */
class LatticeNanoLabActivity : NanoLabActivity() {
    override val tasks = listOf(DecideTask(), DetailsTask())
}

/**
 * "Find details" for a case's text and "person": the app's own prompt and grounding. It keeps what the
 * model said and whether grounding let it through, so a round shows which of the two went wrong.
 */
private class DetailsTask : LabTask {
    override val name = "details"

    private val suggester = MlKitDetailSuggester()

    override suspend fun prepare() {
        val status = NanoModel.client.checkStatus()
        check(status == FeatureStatus.AVAILABLE) { "the model is not available (status $status)" }
    }

    override fun requests(round: JsonObject, case: JsonObject): List<LabRequest> {
        val request = SuggestionRequest(
            sentences = splitSentences(case.getValue("text").jsonPrimitive.content).take(MAX_SENTENCES),
            personName = case.getValue("person").jsonPrimitive.content,
            categories = round.getValue("categories").jsonArray.map { it.jsonPrimitive.content } + GIFT_IDEA,
        )
        return listOf(
            LabRequest("whole") {
                val raw = suggester.suggest(request)
                val kept = ground(request, raw, existing = emptySet())
                buildJsonObject {
                    putJsonArray("said") {
                        raw.forEach {
                            addJsonObject {
                                put("sentence", it.sentenceIndex)
                                put("text", it.text)
                                // No text means the whole sentence, which is what grounding then checks.
                                if (it.text == null) put("whole", request.sentences.getOrNull(it.sentenceIndex))
                                put("category", it.category)
                            }
                        }
                    }
                    putJsonArray("kept") {
                        kept.forEach {
                            addJsonObject {
                                put("text", it.text)
                                put("category", it.category)
                            }
                        }
                    }
                }
            },
        )
    }
}
