package com.closet.features.wardrobe

// [0-9] and not \d, which also takes other scripts' digits on Android.
private val PLAIN = Regex("""[0-9]+(?:[.,][0-9]{0,2})?|[.,][0-9]{1,2}""")
private val GROUPED = Regex("""([1-9][0-9]{0,2}(?:([., '\u00A0\u202F\u2019])[0-9]{3})(?:\2[0-9]{3})*)(?:(?!\2)[.,]([0-9]{1,2}))?""")

/**
 * The price typed as [text], or null when it can't be read as one. A comma and a dot both work as the decimal sign,
 * whatever the phone's language: some keyboards offer only the other one. Followed by exactly three digits, either
 * is a thousands sign ("1,250"), since prices have no thousandths.
 */
internal fun parsePrice(text: String): Double? {
    val price = text.trim()
    if (PLAIN.matches(price)) return price.replace(',', '.').toDoubleOrNull()
    val (whole, _, cents) = GROUPED.matchEntire(price)?.destructured ?: return null
    return "${whole.filter { it in '0'..'9' }}.${cents.ifEmpty { "0" }}".toDoubleOrNull()
}
