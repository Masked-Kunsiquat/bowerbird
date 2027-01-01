package com.closet.features.stats

/** Formats [amount] in the device's default currency with exactly [fractionDigits] fraction digits. */
internal expect fun formatCurrency(amount: Double, fractionDigits: Int = 2): String
