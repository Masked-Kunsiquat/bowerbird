package com.closet.features.recommendations

import com.closet.core.data.model.TemperatureUnit.Celsius
import com.closet.core.data.model.TemperatureUnit.Fahrenheit
import com.closet.features.recommendations.ui.shownTemp
import com.closet.features.recommendations.ui.typedTemp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WeatherSheetTemperatureTest {
    @Test
    fun `the forecast shows in the chosen unit`() {
        assertEquals(listOf("-0.7", "8"), listOf(-0.7, 8.0).map { shownTemp(it, Celsius) })
        assertEquals(listOf("31", "46"), listOf(-0.7, 8.0).map { shownTemp(it, Fahrenheit) })
    }

    @Test
    fun `what is typed counts in the chosen unit`() {
        assertEquals(40.0, typedTemp("40", Celsius))
        assertEquals(4.4, typedTemp("40", Fahrenheit) ?: 0.0, 0.1)
        assertEquals(-40.0, typedTemp("-40", Fahrenheit))
        assertNull(typedTemp("", Fahrenheit))
        assertNull(typedTemp("-", Celsius))
    }
}
