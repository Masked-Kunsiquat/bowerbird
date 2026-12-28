package com.lattice.core.ai

/** Category name for gift ideas; always appended to [SuggestionRequest.categories]. */
const val GIFT_IDEA = "Gift idea"

/** At most this many sentences go into one request. */
const val MAX_SENTENCES = 40

/** At most this many mentioned people get a request per entry. */
const val MAX_PEOPLE = 3

/** The keys of the headings every journal starts with; the person can rename or hide them. */
object BuiltinHeading {
    const val NOTES = "notes"
    const val LIKES = "likes"
    const val DISLIKES = "dislikes"
}

data class SuggestionRequest(
    val sentences: List<String>,
    val personName: String,
    /** The visible category names plus [GIFT_IDEA]. */
    val categories: List<String>,
    /** [sentences] as the entry shows them, with names for handles: what a suggestion says. */
    val readable: List<String> = sentences,
    /** The sentences about this person ([sentencesAbout]). */
    val about: Set<Int> = sentences.indices.toSet(),
    /** The visible [BuiltinHeading]s: key to what the person calls them. */
    val builtin: Map<String, String> = emptyMap(),
)

/** [text] is what the model quoted, null for the whole sentence. An empty [category] leaves the heading to the person. */
data class RawSuggestion(val sentenceIndex: Int, val text: String?, val category: String)

/** Finds candidate person details in an entry's sentences. Throws [OnDeviceAiException]. */
interface DetailSuggester {
    suspend fun suggest(request: SuggestionRequest): List<RawSuggestion>
}
