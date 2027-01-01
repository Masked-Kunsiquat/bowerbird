package com.closet.core.ui.format

import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate

class CurrencyAndLongDateTest {
    private lateinit var original: Locale

    @BeforeTest fun setUp() {
        original = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @AfterTest fun tearDown() = Locale.setDefault(original)

    @Test fun usCurrency() {
        assertEquals("$12.50", formatCurrency(12.5))
    }

    @Test fun theSignStandsWhereTheLocaleWritesIt() {
        assertEquals("$" to "", currencySigns())
        Locale.setDefault(Locale.UK)
        assertEquals("£" to "", currencySigns())
        Locale.setDefault(Locale.GERMANY)
        assertEquals("" to "\u00A0€", currencySigns())
        // A language without a country has no currency of its own, and a right-to-left one has invisible marks.
        for (tag in listOf("es-419", "en-001", "eo", "ar-SA", "he-IL", "fa-IR", "zh-CN-u-nu-hanidec", "ja-JP-u-nu-jpan")) {
            Locale.setDefault(Locale.forLanguageTag(tag))
            for (sign in currencySigns().toList()) assertTrue(sign.none { it in "\u200E\u200F\u061C\u00A4" } && (sign.isEmpty() || sign.isNotBlank()), tag)
        }
    }

    @Test fun usLongDate() {
        assertEquals("April 4, 2026", formatDateLong(LocalDate(2026, 4, 4)))
    }
}
