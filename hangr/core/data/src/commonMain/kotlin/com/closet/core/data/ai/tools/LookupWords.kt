package com.closet.core.data.ai.tools

// People and small models say "handbags" and "wedding"; the lookup tables say "Bags" and "Special
// Occasion". These are the plain cases; anything else still gets an error with the valid values.

private val CATEGORY_ALIASES = mapOf(
    "Footwear" to setOf("shoe"),
    "Bags" to setOf("handbag", "purse"),
    "Activewear" to setOf("sportswear", "gym", "workout"),
    "Swimwear" to setOf("swimsuit", "swim"),
)

private val OCCASION_ALIASES = mapOf(
    "Special Occasion" to setOf("wedding", "party"),
    "Work/Business" to setOf("office", "interview", "meeting"),
    "Athletic" to setOf("gym", "workout", "sport", "running"),
    "Vacation" to setOf("beach", "holiday", "travel"),
)

/** The lower-case words of [text], each brought to one form for its singular and plural. */
internal fun stems(text: String): List<String> =
    text.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }.map(::stem)

/** Plurals the endings below get wrong. A rule for "-ves" would break "olives" and "gloves". */
private val IRREGULAR_PLURALS = mapOf("scarves" to "scarf", "ties" to "tie")

private fun stem(word: String): String = IRREGULAR_PLURALS[word] ?: when {
    word.length <= 3 || word.endsWith("ss") -> word
    word.endsWith("ies") -> word.dropLast(3) + "y"
    word.endsWith("ie") -> word.dropLast(2) + "y"
    listOf("sses", "shes", "ches", "xes").any { word.endsWith(it) } -> word.dropLast(2)
    word.endsWith("s") -> word.dropLast(1)
    else -> word
}

/** [value] is [name] in the singular or plural, or one side of a name like "Hat/Cap". */
internal fun saysName(value: String, name: String): Boolean {
    val said = stems(value)
    return said.isNotEmpty() && (listOf(name) + name.split('/')).any { stems(it) == said }
}

internal fun categoryAlias(value: String): String? = alias(value, CATEGORY_ALIASES)

/** Whether one word of [value] is itself one of [names]: the "bag" in "gym bag". */
internal fun namesOneOf(value: String, names: List<String>): Boolean =
    stems(value).any { word -> names.any { saysName(word, it) } }

internal fun occasionAlias(value: String): String? = alias(value, OCCASION_ALIASES)

/** Null as well when [value] fits two names. */
private fun alias(value: String, aliases: Map<String, Set<String>>): String? {
    val said = stems(value)
    return aliases.filterValues { words -> said.any { it in words } }.keys.singleOrNull()
}
