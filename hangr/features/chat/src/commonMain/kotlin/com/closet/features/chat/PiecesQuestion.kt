package com.closet.features.chat

/** Reads which clothes a plain question names. English only; anything less plain is the assistant's. */
internal object PiecesQuestion {

    /** The clothes an outfit goes around, and the rest of the question as [OutfitQuestion] reads it. */
    data class Around(val pieces: String, val outfit: String)

    private val OWNED = listOf(
        """(?:which|what|how many) (.+?) (?:do i (?:own|have)|have i got)""",
        """(?:do i (?:own|have)|have i got)(?: any| an?| some)? (.+)""",
        """(?:show me|list)(?: all)?(?: of)? my (.+)""",
    ).map { Regex(it) }

    private const val AN_OUTFIT = """(?:show|give|pick|choose|suggest|make|create|build)?(?: me)?(?: an?)? ?outfit"""
    private val AROUND = Regex(
        """(?:what (?:goes|would go|looks good|works|pairs)(?: well| best)?|what (?:should|can|could|do) i (?:wear|put on)|$AN_OUTFIT) """ +
            """(?:with|around) (?:my|the|these|those|this|that) (.+)""",
    )
    private val THE_REST = Regex(""" (?:for|to|on|in|at|when|if|today|tonight|tomorrow|this)\b""")

    private val BEFORE = Regex("""^(?:(?:hey|hi|hello|hangr|ok|okay|so|and|please|can you|could you)[, ]+)+""")
    private val AFTER = Regex("""(?:[, ]+(?:please|pls|thanks|at all|right now|(?:in|from) my (?:closet|wardrobe)))+$""")
    private val SPACES = Regex("""\s+""")

    private fun plain(message: String): String {
        val lower = message.lowercase().replace('’', '\'').replace(SPACES, " ").trim().trimEnd('?', '!', '.', ' ')
        return lower.replace(BEFORE, "").replace(AFTER, "")
    }

    /** "watches" in "Which watches do I own?" */
    fun owned(message: String): String? = plain(message).let { text -> OWNED.firstNotNullOfOrNull { it.matchEntire(text) } }?.groupValues?.get(1)

    /**
     * "black trousers" in "What goes with my black trousers to work?" Every way to read it, the longest name
     * first: a piece may be called "Coat for rain".
     */
    fun around(message: String): List<Around> {
        val named = AROUND.matchEntire(plain(message))?.groupValues?.get(1) ?: return emptyList()
        return (listOf(named.length) + THE_REST.findAll(named).map { it.range.first }.toList().reversed())
            .map { end -> Around(named.take(end), "what should i wear${named.drop(end)}") }
    }
}
