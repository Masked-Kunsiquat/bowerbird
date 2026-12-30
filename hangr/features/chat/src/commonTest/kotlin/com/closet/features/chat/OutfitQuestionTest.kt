package com.closet.features.chat

import com.closet.core.data.ai.OutfitRequest
import com.closet.core.data.ai.SaidWeather
import com.closet.core.data.model.TemperatureUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.datetime.LocalDate

class OutfitQuestionTest {
    // A Sunday.
    private val today = LocalDate(2026, 12, 27)

    private fun read(text: String, unit: TemperatureUnit = TemperatureUnit.Fahrenheit) = OutfitQuestion.read(text, today, unit)

    private fun on(day: Int, occasion: String? = null, said: SaidWeather? = null) = OutfitRequest(LocalDate(2026, 12, day), occasion, said)

    @Test
    fun `an outfit for an occasion`() {
        val expected = mapOf(
            "What should I wear to a job interview?" to "Work/Business",
            "Show me a work outfit" to "Work/Business",
            "what should I wear for my interview" to "Work/Business",
            "help me pick an outfit for a first date" to "Date Night",
            "What can I wear to a wedding?" to "Special Occasion",
            "Put together a gym outfit" to "Athletic",
            "what should I wear for a hike" to "Outdoor/Hiking",
            "outfit for a beach trip?" to "Vacation",
            "Can you suggest something casual to wear" to "Casual",
            "what should i wear to a funeral" to "Formal",
            "What should I wear?" to null,
            "I need an outfit" to null,
        )
        for ((text, occasion) in expected) assertEquals(on(27, occasion), read(text), text)
    }

    @Test
    fun `the day asked for`() {
        assertEquals(on(27), read("What should I wear tonight?"))
        assertEquals(on(28, "Work/Business"), read("what should I wear to a job interview tomorrow"))
        assertEquals(LocalDate(2027, 1, 1), read("what should I wear on Friday")?.date)
        assertEquals(on(27), read("What should I wear on Sunday?"))
        assertEquals(on(27), read("what should I wear this weekend"))
        assertNull(read("what should I wear today and tomorrow"))
        assertNull(read("what should I wear on Monday and Tuesday"))
        assertNull(read("what should I wear on Monday and on Mondaywork"))
    }

    @Test
    fun `the weather it names`() {
        val rain = SaidWeather(isRaining = true)
        assertEquals(on(27, said = rain), read("Pick me something for a rainy day"))
        assertEquals(on(27, said = rain), read("what do I wear if it rains"))
        assertEquals(on(27, said = SaidWeather(1.0, 7.0, isWindy = true)), read("What should I wear when it's cold and windy?"))
        assertEquals(4.4, read("what's a good outfit for 40 degree weather")?.said?.lowC ?: 0.0, 0.1)
        assertEquals(-5.0, read("what should I wear at -5 degrees celsius")?.said?.lowC)
        assertEquals(30.0, read("what should I wear at 30 degrees", TemperatureUnit.Celsius)?.said?.highC)
        assertNull(read("what should I wear when it's hot or cold"))
        assertNull(read("what should I wear at 5 degrees celsius or -5 degrees celsius"))
        assertNull(read("what should I wear at -5 degrees celsius or 5 degrees celsius"))
    }

    @Test
    fun `anything it does not fully understand stays with the assistant`() {
        listOf(
            "what should I never wear to a funeral",
            "what shouldn't I wear to a wedding",
            "What goes with my black trousers?",
            "what can I wear with black jeans",
            "Which jacket should I wear?",
            "what should I wear to a quinceanera",
            "what should my husband wear to a wedding",
            "what should I wear to a work party",
            "what should I wear on April 4",
            "what should I wear next Friday",
            "what is the most worn outfit at weddings",
            "log my outfit for today",
            "Show me my outfit for today",
            "what outfit did I wear last",
            "what do I wear least",
            "how many times a week should I wear jeans",
            "how many outfits do I have",
            "delete the outfit",
            "I like that outfit",
            "is it okay to wear white after Labor Day",
            "Was soll ich heute anziehen?",
            "hello",
            "",
        ).forEach { assertNull(read(it), it) }
    }
}
