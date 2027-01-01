package com.closet.features.recommendations

import com.closet.core.data.model.TemperatureUnit.Celsius
import com.closet.core.data.model.TemperatureUnit.Fahrenheit
import com.closet.features.recommendations.model.WeatherConditions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SuggestionFormTest {
    @Test
    fun `the forecast shows in the chosen unit`() {
        assertEquals(listOf("-0.7", "8"), listOf(-0.7, 8.0).map { shownTemp(it, Celsius) })
        assertEquals(listOf("31", "46"), listOf(-0.7, 8.0).map { shownTemp(it, Fahrenheit) })
    }

    @Test
    fun `what is typed counts in the chosen unit`() {
        assertEquals(40.0, enteredTemp("40", Celsius))
        assertEquals(12.5, enteredTemp("12,5", Celsius))
        assertEquals(4.4, enteredTemp("40", Fahrenheit) ?: 0.0, 0.1)
        assertEquals(-40.0, enteredTemp("-40", Fahrenheit))
        assertNull(enteredTemp("", Fahrenheit))
        assertNull(enteredTemp("-", Celsius))
    }

    @Test
    fun `an untouched forecast keeps its exact value`() {
        assertEquals("59", shownTemp(14.9, Fahrenheit))
        assertEquals(14.9, enteredTemp("59", Fahrenheit, forecast = 14.9))
        assertEquals(15.6, enteredTemp("60", Fahrenheit, forecast = 14.9) ?: 0.0, 0.1)
    }

    @Test
    fun aTemperatureCanBeTypedWithAPointOrAComma() {
        for (typed in listOf("12,5", "12.5", "-3,", ",5")) {
            for (end in 0..typed.length) assertTrue(isTempSoFar(typed.take(end)), typed.take(end))
        }
        for (typed in listOf("1,2,3", "1,2.3", "12a", "1-")) assertFalse(isTempSoFar(typed), typed)
    }

    @Test
    fun `nothing filled in means no weather, and a forecast left alone keeps its exact values`() {
        assertNull(SuggestionForm(unit = Fahrenheit).weather())
        val forecast = WeatherConditions(tempLowC = 4.4, tempHighC = 9.7, isRaining = false, isWindy = true)
        val form = SuggestionForm(unit = Fahrenheit).filledIn(forecast)
        assertEquals(forecast, form.weather())
        assertEquals(forecast.copy(tempHighC = 10.0), form.copy(high = "50").weather())
        assertNull(form.copy(low = "", high = "").weather(), "wind without a temperature")
    }
}
