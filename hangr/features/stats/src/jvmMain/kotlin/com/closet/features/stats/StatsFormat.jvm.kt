package com.closet.features.stats

import java.text.NumberFormat

internal actual fun formatCurrency(amount: Double, fractionDigits: Int): String =
    NumberFormat.getCurrencyInstance().apply {
        minimumFractionDigits = fractionDigits
        maximumFractionDigits = fractionDigits
    }.format(amount)
