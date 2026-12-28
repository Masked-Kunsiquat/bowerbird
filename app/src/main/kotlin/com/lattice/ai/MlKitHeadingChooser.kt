package com.lattice.ai

import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.decision.DecisionMaker
import com.google.mlkit.genai.decision.DecisionMaking
import com.google.mlkit.genai.decision.choiceQuestion
import com.google.mlkit.genai.decision.decisionRequest
import com.lattice.core.ai.HeadingChooser
import com.lattice.core.ai.HeadingOption
import kotlinx.coroutines.CancellationException
import shared.nano.OnDeviceAiException
import shared.nano.OnDeviceAiException.Reason
import shared.nano.mlkit.toOnDeviceAiException

/**
 * [HeadingChooser] with ML Kit's Decisions API, which needs Gemini Nano v4. The library is an alpha: this is the only
 * file of the app that uses it, and without it "Find details" works as on any other phone with Nano.
 *
 * Logs nothing: the question holds a sentence of the journal.
 */
internal class MlKitHeadingChooser(newClient: () -> DecisionMaker = { DecisionMaking.getClient() }) : HeadingChooser {
    /** Made on first use and never closed, as [NanoModel]'s. */
    private val client by lazy(newClient)

    /** Any failure here means no: the other way of finding details then says what is wrong with Nano, if anything. */
    override suspend fun isAvailable(): Boolean = try {
        client.checkStatus() == FeatureStatus.AVAILABLE
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        false
    }

    override suspend fun choose(text: String, question: String, options: List<HeadingOption>): Map<String, Float> = try {
        val request = decisionRequest(text) { choiceQuestion(ID, question) { for (option in options) option(option.label, option.meaning) } }
        client.decide(request).choiceResult(ID)?.probabilities ?: throw OnDeviceAiException(Reason.FAILED)
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        throw e.toOnDeviceAiException()
    }

    private companion object {
        const val ID = "heading"
    }
}
