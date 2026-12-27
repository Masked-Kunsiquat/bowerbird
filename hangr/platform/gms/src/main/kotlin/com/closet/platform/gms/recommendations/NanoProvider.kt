package com.closet.platform.gms.recommendations

import com.closet.core.data.ai.OutfitAiProvider
import com.closet.core.data.ai.OutfitComboPayload
import com.closet.core.data.ai.OutfitPrompt
import com.closet.core.data.ai.OutfitReason
import com.closet.features.recommendations.ai.OnDeviceRecommendationProvider
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Feature
import com.google.mlkit.genai.prompt.GenerateContentRequest
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import com.google.mlkit.genai.prompt.generateTypedContentRequest
import kotlinx.serialization.json.Json
import shared.nano.NanoInitializer
import shared.nano.OnDeviceAiException
import shared.nano.mlkit.MlKitNanoInitializer
import shared.nano.mlkit.shouldFallBackToPlainText
import shared.nano.mlkit.toOnDeviceAiException
import shared.nano.mlkit.typedResponseOrNull
import timber.log.Timber

// ---------------------------------------------------------------------------
// Internal inference engine abstraction
// ---------------------------------------------------------------------------

/**
 * Internal abstraction over the MLKit GenAI Prompt API.
 * Isolates the ML Kit API surface from [NanoProvider].
 */
internal interface NanoInferenceEngine {
    /** Returns the current feature availability status from AICore. */
    suspend fun checkStatus(): Int

    /**
     * Runs inference and returns the raw model output text.
     * Throws on model error or [com.google.mlkit.common.MlKitException].
     */
    suspend fun generate(prompt: String): String
}

/** The Gemini Nano client for setup and the reasons for outfits, created on first use. */
internal object NanoModel {
    val client: GenerativeModel by lazy { Generation.getClient() }
}

/**
 * Real implementation backed by [Generation] (com.google.mlkit:genai-prompt).
 */
internal class MlKitNanoInferenceEngine : NanoInferenceEngine {

    private val model get() = NanoModel.client

    override suspend fun checkStatus(): Int = model.checkStatus()

    private fun request(prompt: String) = generateContentRequest(TextPart(prompt)) {
        temperature = 0.2f
        topK = 40
        maxOutputTokens = 512
    }

    /**
     * Uses structured output ([NanoOutfitReasons]) when the model supports it, serialized back to
     * the same JSON array text as the plain path. Falls back to plain text when structured
     * output is unavailable, fails in a way [shouldFallBackToPlainText] accepts, or returns no
     * reasons.
     */
    override suspend fun generate(prompt: String): String = try {
        val request = request(prompt)
        generateStructured(request) ?: generatePlain(request)
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        throw e.toOnDeviceAiException()
    }

    /** Typed picks as JSON text, or null to fall back to plain text. */
    private suspend fun generateStructured(request: GenerateContentRequest): String? {
        val available = try {
            Feature.STRUCTURED_OUTPUT in model.getAvailableFeatures()
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Timber.tag(TAG).d(e, "getAvailableFeatures failed — using plain text")
            false
        }
        if (!available) return null
        val reasons = try {
            val response = model.generateContent(generateTypedContentRequest(request, NanoOutfitReasons::class))
            typedResponseOrNull(response.candidates.map { it.response }) { it.reasons.isEmpty() }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            if (!shouldFallBackToPlainText(e)) throw e
            Timber.tag(TAG).d(e, "Structured output failed — falling back to plain text")
            return null
        } ?: run {
            Timber.tag(TAG).d("Structured output returned no reasons — falling back to plain text")
            return null
        }
        return reasons.toResponseJson()
    }

    private suspend fun generatePlain(request: GenerateContentRequest): String =
        model.generateContent(request).candidates.firstOrNull()?.text
            ?: throw OnDeviceAiException(OnDeviceAiException.Reason.FAILED)

    private companion object {
        const val TAG = "NanoInferenceEngine"
    }
}

// ---------------------------------------------------------------------------
// NanoProvider
// ---------------------------------------------------------------------------

/**
 * [OutfitAiProvider] backed by the MLKit GenAI Prompt API (Gemini Nano on-device).
 *
 * No API key required. Runs entirely on-device via Android AICore. Available on
 * supported devices (Pixel 6+, Galaxy S24+, etc.) once the model is downloaded.
 * Callers must check [com.closet.core.data.repository.AiPreferencesRepository.getAiReady]
 * before invoking — this provider returns [Result.failure] immediately if Nano
 * is not [FeatureStatus.AVAILABLE].
 *
 * Setup is [MlKitNanoInitializer], shared with Lattice; the settings screen persists the token limit it
 * reports.
 *
 * It answers with a JSON array ([OutfitPrompt]). hangr chooses the outfits before Nano is asked; an answer
 * that can't be read only leaves them without a reason.
 *
 * Bound to [OutfitAiProvider] and [NanoInitializer] via
 * [com.closet.platform.gms.di.gmsModule].
 */
class NanoProvider(
    private val json: Json,
) : OnDeviceRecommendationProvider, NanoInitializer by MlKitNanoInitializer({ NanoModel.client }) {

    private val engine: NanoInferenceEngine = MlKitNanoInferenceEngine()

    companion object {
        private const val TAG = "NanoProvider"
    }

    // ── OutfitAiProvider ──────────────────────────────────────────────────────

    override suspend fun explainOutfits(outfits: List<OutfitComboPayload>): Result<List<OutfitReason>> {
        if (outfits.isEmpty()) {
            return Result.failure(IllegalArgumentException("No outfits to explain"))
        }

        val status = try {
            engine.checkStatus()
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Timber.tag(TAG).w(e, "explainOutfits: checkStatus threw — Nano unavailable")
            return Result.failure(e.toOnDeviceAiException())
        }
        if (status != FeatureStatus.AVAILABLE) {
            return Result.failure(OnDeviceAiException(OnDeviceAiException.Reason.NOT_AVAILABLE))
        }

        return try {
            val answer = engine.generate("${OutfitPrompt.SYSTEM}\n\n${OutfitPrompt.message(outfits)}")
            Result.success(OutfitPrompt.reasons(json, answer, outfits))
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Timber.tag(TAG).w(e, "NanoProvider inference failed")
            Result.failure(e)
        }
    }
}
