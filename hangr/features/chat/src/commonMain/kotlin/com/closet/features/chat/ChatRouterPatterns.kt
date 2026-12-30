package com.closet.features.chat

/**
 * Regex patterns and pure-logic matchers extracted from [ChatRouter] so that unit tests can
 * call the exact production matching/parsing functions without instantiating [ChatRouter]
 * (whose constructor calls `LanguageIdentification.getClient()`, a GMS call unavailable in
 * local unit tests).
 */
internal object ChatRouterPatterns {

    val ITEM_NAME_PATTERN = Regex(
        """(?:how many times (?:have i |did i |i've )?(?:worn|wear|wore)|(?:wear count|wears)(?: for| on| of| does| do| has| have)?|worn|wear|wore|put on) """ +
            """(?:my |the |that |this |those |these )?(.+?)(?:\?|$)""",
    )

    internal const val COUNT_WORDS = "a|an|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve"
    private val DAYS_PER_UNIT = mapOf("day" to 1, "week" to 7, "fortnight" to 14, "month" to 30, "year" to 365)

    private val DAYS_PATTERN = Regex("""\b(?:(last|past)\s+)?(?:(\d+|$COUNT_WORDS)\s*)?(day|week|fortnight|month|year)(s?)\b""")
    private val HALF_PATTERN = Regex("""\bhalf\b""")

    /** Any sign of a period: a number, or a unit, also one [DAYS_PATTERN] doesn't know ("5 weekdays"). */
    private val PERIOD_SIGN_PATTERN =
        Regex("""\d|\b(?:hour|day|night|weekday|weekend|week|fortnight|month|quarter|season|year|decade)s?\b""")

    private const val WEEKDAYS = "monday|tuesday|wednesday|thursday|friday|saturday|sunday"
    private const val MONTHS = "january|february|march|april|may|june|july|august|september|october|november|december"
    private const val SEASONS = "spring|summer|fall|autumn|winter|season"

    private val PERIOD_PATTERN = Regex(
        """\b(?:days|(?:\d+|a|an|one|per|every|this|last) day|weeks?|weekend|fortnight|months?|years?|since|yesterday|ago|night|$WEEKDAYS)\b|""" +
            """\b(?:in|on|during|last|this|since|over|for|of) (?:the )?(?:$MONTHS|$SEASONS)\b|\b(?:$MONTHS) \d|\d{4}-\d{2}|\b(?:19|20)\d{2}\b""",
    )

    private val UNCOUNTABLE_PERIOD_PATTERN = Regex(
        """\bsince\b|\bthis (?:week|month|year)\b|\b(?:in|during|last|this|all|over) (?:the )?(?:$MONTHS|$SEASONS)\b|\b(?:19|20)\d{2}\b""",
    )

    private val NOT_WORN_PATTERN = Regex("""\b(?:haven'?t|have i not|not) (?:i )?worn\b|\bunworn\b""")

    /** What can follow "most worn" when all pieces are meant: nothing, or a word for any piece. */
    private const val ANY_PIECE = "items?|things?|pieces?|garments?|articles?|clothes|clothing"
    private val MOST_WORN_OF_PATTERN = Regex("""\bmost[- ](?:frequently )?worn (?!(?:$ANY_PIECE|in|of|by)\b)[a-z]""")
    private val WHICH_KIND_PATTERN =
        Regex("""\b(?:which|what) (?!(?:$ANY_PIECE|one|is|are|do|did|have|has|of|was|gets?)\b)[a-z]+(?: [a-z]+)? (?:do|did|have) i\b""")

    /** Words that narrow a question to some of the clothes. Singular; [KIND_PATTERN] allows the plural. */
    private const val GARMENTS =
        "top|t-?shirt|tee|tank|blouse|shirt|polo|sweater|jumper|hoodie|sweatshirt|cardigan|bodysuit|bottom|jean|trouser|pant|chino|short|skirt|" +
            "legging|jogger|sweatpant|slack|dress|gown|jumpsuit|romper|outerwear|jacket|coat|raincoat|blazer|vest|parka|suit|" +
            "footwear|shoe|sneaker|trainer|boot|heel|" +
            "loafer|sandal|flat|flip-?flop|slipper|pump|accessory|accessories|belt|hat|cap|beanie|scarf|scarves|glove|sunglasses|watch|jewelry|necklace|" +
            "earring|bracelet|ring|tie|cufflink|bag|handbag|purse|backpack|clutch|tote|activewear|sportswear|swimwear|swimsuit|bikini|" +
            "one-piece|rash guard|underwear|bra|" +
            "sock|tights|pajama|loungewear|overall|tunic|trunk|duffel|crossbody|bralette"
    private const val COLORS =
        "black|white|gr[ae]y|beige|brown|tan|cream|navy|blue|teal|green|olive|yellow|orange|red|burgundy|maroon|pink|purple|gold|silver|mint|charcoal"
    private const val MATERIALS =
        "cotton|polyester|wool|linen|silk|denim|leather|suede|velvet|cashmere|nylon|spandex|elastane|rayon|viscose|fleece|chiffon|satin|" +
            "corduroy|jersey|mesh|modal|bamboo"
    private const val PATTERNS =
        "striped?|plaid|tartan|checkered|checked|floral|geometric|animal[- ]print|abstract|tie[- ]dyed?|camouflage|camo|paisley|polka[- ]dots?|" +
            "houndstooth|graphic|color[- ]block|ombr[eé]|patterned"
    private const val CONTEXTS = "work|office|gym|sports?|workout|formal|casual|party|wedding|hiking|vacation|beach|date|$SEASONS"
    private val KIND_PATTERN = Regex(
        """\b(?:$GARMENTS)(?:s|es)?\b|\b(?:$COLORS)\b|\b(?:$MATERIALS|$PATTERNS)\b|""" +
            """\b(?:$CONTEXTS) (?:$ANY_PIECE|wear|stuff|outfits?)\b|\b(?:for|to) (?:the |a )?(?:$CONTEXTS)\b""",
    )

    private val ADVICE_PATTERN = Regex("""\bshould (?:i|you|one) (?:never |not )?(?:wear|do)\b|\bhow (?:often|many times)\b.*\bshould\b""")

    // Near the start: "what do i wear the most, and how many times?" is still about the most worn.
    private val HOW_OFTEN_PATTERN = Regex("""^.{0,16}\bhow (?:often|many times)\b""")
    private val PLAIN_WORN_ON_PATTERN = Regex("""^what (?:did i wear|was i wearing) [^,.;]{3,30}$""")

    private val WEAR_PATTERN = Regex("""\b(?:worn|wore|wear|wears|wearing|put on|used)\b""")
    private const val COUNT_PHRASES = "how many|number of|count"

    // The words before the noun never run over a second count phrase ("count how many items"), and "from my closet" is all of it.
    private val COUNT_OF_PATTERN = Regex(
        """\b(?:$COUNT_PHRASES)\b((?:(?!\b(?:$COUNT_PHRASES)\b)[^,.;?!]){0,40}?)\b(?:items?|clothes|clothing|garments?|pieces?|articles?|things)\b""" +
            """( (?:from|by|made)\b(?! (?:my|the|our) (?:whole |entire )?(?:closet|wardrobe)\b))?""",
    )
    private val WORDS_FOR_ALL = "of|the|my|all|total|different|individual|separate|single|unique|actual|distinct|articles|pieces|items".split("|").toSet()
    private val NEGATIVE_PATTERN =
        Regex("""n'?t\b|\b(?:not|no|never|none|nothing|without|zero|yet|unworn|unused|overdue|neglect\w*|ignor\w*|forg\w*|tags?)\b""")

    /** Words that point at something said before, or are no name. */
    private val NOT_A_NAME = Regex("""(?:it|this|that|them|these|those|one|ones|most|least|both|all|any|something|anything|everything|out|more|a lot)\b.*""")
    private val AFTER_THE_NAME = Regex("""[\s,]+(?:lol|please|pls|thanks|so far|in total|total|altogether|ever|now|yet|before|have|has|had|got|gotten)$""")

    // Anchored at ^ so only the leading "what" is checked against the 15-char gap limit.
    // Without the anchor, containsMatchIn() would find a second "what" mid-sentence
    // (e.g. "what goes with what i wore on tuesday") and incorrectly trigger routing.
    val WORE_ON_INTERROGATIVE_PATTERN = Regex("""^\bwhat\b.{0,15}\bi\b\s*\bwore on\b""")

    // Matches explicit never-worn history phrasings. The trailing alternative handles
    // "never been worn" which doesn't fit the .{0,20} gap structure of the first branch.
    private val NEVER_WORN_PATTERN = Regex(
        """\bnever\b.{0,20}\b(?:worn|wore|tried on)\b|\bnever been worn\b""",
    )

    /**
     * Extracts an item name from a wear-count query.
     * Returns null if no name can be confidently extracted.
     */
    fun matchItemName(lower: String): String? {
        val match = ITEM_NAME_PATTERN.find(lower) ?: return null
        var name = match.groupValues[1].trim().trimEnd('.', '!', ',').trim()
        while (true) name = AFTER_THE_NAME.replace(name, "").takeIf { it != name } ?: break
        return name.takeIf { it.isNotBlank() && !NOT_A_NAME.matches(it) }
    }

    /**
     * Extracts a day count from a not-worn-since query: "2 weeks" → 14, "a month" and "the last
     * month" → 30. Returns null when there is none ("lately") and when it can't be read as a whole:
     * [mentionsUncountablePeriod] tells the two apart.
     */
    fun parseDays(lower: String): Int? {
        // One period only: "a year and two months" is not a year.
        val match = DAYS_PATTERN.findAll(lower.replace("these days", "")).singleOrNull() ?: return null
        if (HALF_PATTERN.containsMatchIn(lower)) return null
        val (last, count, unit, plural) = match.destructured
        val number = when {
            count.isNotEmpty() -> parseCount(count) ?: return null
            last.isNotEmpty() && plural.isEmpty() -> 1
            else -> return null
        }
        // More than a few decades is a typo, or a number too big to count back.
        return (number.toLong() * DAYS_PER_UNIT.getValue(unit)).takeIf { it in 1..20_000 }?.toInt()
    }

    /** "3" → 3, "three" → 3, "a" → 1; null for a number too big to be one. [count] is digits or one of [COUNT_WORDS]. */
    internal fun parseCount(count: String): Int? =
        if (count[0].isDigit()) count.toIntOrNull() else COUNT_WORDS.split("|").indexOf(count).minus(1).coerceAtLeast(1)

    /** Whether the question is about some time, and not simply about all of it. */
    fun mentionsPeriod(lower: String): Boolean = PERIOD_PATTERN.containsMatchIn(lower)

    /** Whether it names a period that can't be counted back from today: "since March", "this winter", "a couple of weeks". */
    fun mentionsUncountablePeriod(lower: String): Boolean =
        UNCOUNTABLE_PERIOD_PATTERN.containsMatchIn(lower) ||
            (PERIOD_SIGN_PATTERN.containsMatchIn(lower.replace("these days", "")) && parseDays(lower) == null)

    /** Whether advice is asked for ("what should I wear"), which no fact about the wardrobe answers. */
    fun asksForAdvice(lower: String): Boolean = ADVICE_PATTERN.containsMatchIn(lower)

    /** Whether a number of times is asked for, so only a wear count can be the answer. */
    fun asksHowOften(lower: String): Boolean = HOW_OFTEN_PATTERN.containsMatchIn(lower)

    /** Whether it plainly asks what was worn, and nothing else; the date still has to be read. */
    fun plainlyAsksWhatIWore(lower: String): Boolean = PLAIN_WORN_ON_PATTERN.containsMatchIn(lower) && " with" !in lower

    /**
     * Whether it asks what *was* worn: a form of "wear" and nothing that turns it around. The
     * classifier hardly tells "what have I worn lately" from "what haven't I worn lately".
     */
    fun asksWhatWasWorn(lower: String): Boolean = WEAR_PATTERN.containsMatchIn(lower) && !NEGATIVE_PATTERN.containsMatchIn(lower)

    /** Whether "most worn" is about one kind of clothes ("my most worn shirt", "which shoes do I wear most"). */
    fun asksMostWornOfAKind(lower: String): Boolean =
        MOST_WORN_OF_PATTERN.containsMatchIn(lower) || WHICH_KIND_PATTERN.containsMatchIn(lower)

    /** Whether it is about some of the clothes only ("which shoes haven't I worn"), where an answer about all of them is wrong. */
    fun asksAboutAKind(lower: String): Boolean = KIND_PATTERN.containsMatchIn(lower)

    /**
     * Whether a count asks for the pieces of one brand, or of a kind no list here knows: "how many Northline items",
     * "how many pieces from Northline". Only words that mean all of them may stand before the noun.
     */
    fun countsOnlySome(lower: String): Boolean = COUNT_OF_PATTERN.findAll(lower).any { match ->
        val (before, after) = match.destructured
        after.isNotEmpty() || before.split(' ').any { it.isNotBlank() && it !in WORDS_FOR_ALL }
    }

    fun matchesWoreOnInterrogative(lower: String): Boolean =
        WORE_ON_INTERROGATIVE_PATTERN.containsMatchIn(lower)

    fun matchesNeverWorn(lower: String): Boolean =
        NEVER_WORN_PATTERN.containsMatchIn(lower)

    fun matchesNotWornSince(lower: String): Boolean =
        NOT_WORN_PATTERN.containsMatchIn(lower) &&
            (DAYS_PATTERN.containsMatchIn(lower) || "lately" in lower || "recently" in lower)
}
