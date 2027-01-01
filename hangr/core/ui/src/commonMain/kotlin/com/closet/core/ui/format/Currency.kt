package com.closet.core.ui.format

/** [amount] in the device locale's currency format, e.g. "$12.50". */
expect fun formatCurrency(amount: Double): String

/** What the device locale writes before and after an amount: "$" and "", or "" and " €". */
fun currencySigns(): Pair<String, String> {
    val zero = formatCurrency(0.0)
    return zero.substring(0, zero.indexOfFirst(Char::isDigit)) to zero.substring(zero.indexOfLast(Char::isDigit) + 1)
}
