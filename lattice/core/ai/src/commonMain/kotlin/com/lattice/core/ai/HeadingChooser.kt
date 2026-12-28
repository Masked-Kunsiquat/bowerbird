package com.lattice.core.ai

/** One answer to choose from: what it is called, and what it means. */
data class HeadingOption(val label: String, val meaning: String)

/** Asks the phone's model one multiple-choice question. Not every phone with suggestions has a model that can. */
interface HeadingChooser {
    suspend fun isAvailable(): Boolean

    /** How likely each of [options] is the answer to [question] about [text], by label. Throws `OnDeviceAiException`. */
    suspend fun choose(text: String, question: String, options: List<HeadingOption>): Map<String, Float>
}

/** The question about one sentence, and its options. Tried in `tools/nano/lattice-headings`: change them there first. */
internal object HeadingQuestion {
    const val TEXT = "Which heading does this sentence belong under, on a page of facts about the person named first?"
    const val NONE = "none"
    const val LIKES = "Likes"
    const val DISLIKES = "Dislikes"

    /** Always asked, whatever headings the journal has: explaining them is what makes the answers right. */
    private val EXPLAINED = listOf(
        HeadingOption(LIKES, "Something that person likes, loves or wants"),
        HeadingOption(DISLIKES, "Something that person dislikes, avoids or refuses"),
        HeadingOption("Family", "Who that person's relatives, partner or children are"),
        HeadingOption("Work", "That person's job, employer or work life"),
        HeadingOption("Health", "That person's health, body or an allergy"),
        HeadingOption("Plans", "Something that person is going to do or hopes to do later"),
        HeadingOption(GIFT_IDEA, "A thing that person would be happy to get as a present"),
    )
    private val NO_FACT =
        HeadingOption(NONE, "No lasting fact about that person: only what happened that day, or it is about someone else")

    /** At most this many of the person's own headings are offered. */
    private const val MAX_OWN = 8

    fun options(request: SuggestionRequest): List<HeadingOption> {
        val known = (EXPLAINED + NO_FACT).map { it.label.lowercase() } + request.builtin.values.map { it.lowercase() }
        val own = request.categories.filter { it.isNotBlank() && it.lowercase() !in known }.distinctBy { it.lowercase() }.take(MAX_OWN)
        return EXPLAINED + own.map { HeadingOption(it, it) } + NO_FACT
    }

    /** The journal's own heading for the answer [label]: the one with that name, or else its Notes. Empty when there is neither. */
    fun category(label: String, request: SuggestionRequest): String {
        val key = when (label) {
            LIKES -> BuiltinHeading.LIKES
            DISLIKES -> BuiltinHeading.DISLIKES
            else -> null
        }
        return request.builtin[key]
            ?: request.categories.firstOrNull { it.equals(label, ignoreCase = true) }
            ?: request.builtin[BuiltinHeading.NOTES].orEmpty()
    }
}
