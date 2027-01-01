package com.closet.core.ui.format

/** [amount] in the device locale's currency format, e.g. "$12.50". */
expect fun formatCurrency(amount: Double): String

/** What the device locale writes before and after an amount: "$" and "", or "" and " €". Both empty when it has no sign. */
fun currencySigns(): Pair<String, String> {
    val zero = formatCurrency(0.0)
    val first = zero.indexOfFirst(Char::isDigit)
    // Some number systems write zero with a character that is no digit ("〇").
    if (first < 0) return "" to ""
    return zero.substring(0, first).sign() to zero.substring(zero.indexOfLast(Char::isDigit) + 1).sign()
}

/** Without the invisible marks of right-to-left languages, and without "¤", which stands for an unknown currency. */
private fun String.sign(): String = filterNot { it in "\u200E\u200F\u061C\u00A4" }.ifBlank { "" }
