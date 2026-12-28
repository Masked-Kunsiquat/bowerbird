package com.lattice.core.ai

import kotlin.math.max
import shared.nano.OnDeviceAiException
import shared.nano.OnDeviceAiException.Reason

/**
 * Finds details by asking [chooser], for each sentence about the person, which heading it belongs under, "no lasting
 * fact" being one of the answers (#154). The model writes nothing: a suggestion is the sentence itself. A phone that
 * can't answer such questions, or fails to, uses [fallback].
 *
 * The surest come first; the caller takes the first few.
 */
class SentenceDetailSuggester(private val chooser: HeadingChooser, private val fallback: DetailSuggester) : DetailSuggester {
    override suspend fun suggest(request: SuggestionRequest): List<RawSuggestion> {
        if (!chooser.isAvailable()) return fallback.suggest(request)
        return try {
            chosen(request)
        } catch (e: OnDeviceAiException) {
            if (e.reason in TRY_LATER) throw e
            fallback.suggest(request)
        }
    }

    private suspend fun chosen(request: SuggestionRequest): List<RawSuggestion> {
        val options = HeadingQuestion.options(request)
        return request.about.sorted().mapNotNull { index ->
            val sentence = request.readable.getOrNull(index) ?: return@mapNotNull null
            val chances = chooser.choose("${request.personName}: $sentence", HeadingQuestion.TEXT, options)
            val (label, chance) = chances.maxByOrNull { it.value } ?: return@mapNotNull null
            if (chance < max(MIN_CHANCE, chances[HeadingQuestion.NONE] ?: 0f) || label == HeadingQuestion.NONE) return@mapNotNull null
            chance to RawSuggestion(index, null, HeadingQuestion.category(label, request))
        }.sortedByDescending { it.first }.map { it.second }
    }

    private companion object {
        /** Below this the model is guessing. */
        const val MIN_CHANCE = 0.3f

        /** The other way asks the same model, so it would fail the same way. */
        val TRY_LATER = setOf(Reason.BUSY, Reason.BACKGROUND_BLOCKED, Reason.QUOTA_EXCEEDED)
    }
}
