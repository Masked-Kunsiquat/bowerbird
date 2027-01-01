package com.closet.features.chat

import com.closet.core.data.ai.ChatResponse
import com.closet.core.data.ai.OutfitMiss
import com.closet.core.data.ai.OutfitRequest
import com.closet.core.data.ai.OutfitSuggester
import com.closet.core.data.ai.OutfitWeather
import com.closet.core.data.ai.SuggestedOutfit
import com.closet.core.data.ai.tools.PieceFinder
import com.closet.core.data.model.CategoryEntity
import com.closet.core.data.model.ClothingItemDetail
import com.closet.core.data.model.ClothingItemEntity
import com.closet.core.data.model.TemperatureUnit
import com.closet.core.data.model.WashStatus
import com.closet.core.data.repository.WeatherPreferencesRepository
import com.closet.core.data.time.AppClock
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate

class OutfitAnswererTest {
    private val clock = mockk<AppClock> { every { today() } returns LocalDate(2026, 12, 27) }
    private var asked: OutfitRequest? = null
    private val finder = mockk<PieceFinder> {
        // Words the closet doesn't know.
        coEvery { find(any(), any()) } returns null
        coEvery { find("black trousers", onePiece = true) } returns listOf(piece(7, WashStatus.Clean), piece(8, WashStatus.Dirty))
        coEvery { find("blue blazer", onePiece = true) } returns listOf(piece(9, WashStatus.Dirty))
        coEvery { find("green tie", onePiece = true) } returns emptyList()
        coEvery { find("coat for rain", onePiece = true) } returns listOf(piece(10, WashStatus.Clean))
        coEvery { find("running shorts", onePiece = true) } returns
            listOf(piece(11, WashStatus.Clean, CategoryEntity(8, "Activewear", sortOrder = 8, outfitRole = "Other")))
    }

    private fun piece(id: Long, wash: WashStatus, kind: CategoryEntity = CategoryEntity(1, "Bottoms", sortOrder = 1, outfitRole = "Bottom")) =
        mockk<ClothingItemDetail> {
            every { item } returns ClothingItemEntity(id = id, name = "Piece $id", washStatus = wash)
            every { category } returns kind
        }

    private suspend fun answer(text: String, outfit: SuggestedOutfit, unit: TemperatureUnit = TemperatureUnit.Celsius): ChatResponse? {
        val preferences = mockk<WeatherPreferencesRepository> { every { getTemperatureUnit() } returns flowOf(unit) }
        val suggester = OutfitSuggester { request -> outfit.also { asked = request } }
        return OutfitAnswerer(suggester, preferences, clock, finder).answer(text)
    }

    private suspend fun said(text: String, outfit: SuggestedOutfit, unit: TemperatureUnit = TemperatureUnit.Celsius) =
        (answer(text, outfit, unit) as ChatResponse.WithOutfit).text

    @Test
    fun `the outfit comes with the weather it went by`() = runTest {
        val outfit = SuggestedOutfit(listOf(3, 1, 2), OutfitWeather(2.0, 7.0, isRaining = true))
        val question = "What should I wear to work tomorrow?"
        assertEquals(
            ChatResponse.WithOutfit("Here's an outfit for work tomorrow, going by 2 to 7 °C with rain.", listOf(3, 1, 2), "", date = LocalDate(2026, 12, 28)),
            answer(question, outfit),
        )
        assertEquals(OutfitRequest(LocalDate(2026, 12, 28), "Work/Business"), asked)
        assertEquals("Here's an outfit for Friday, January 1, going by 2 to 7 °C with rain.", said("What should I wear on Friday?", outfit))
        assertEquals("Here's an outfit for work tomorrow, going by 36 to 45 °F with rain.", said(question, outfit, TemperatureUnit.Fahrenheit))
    }

    @Test
    fun `it says what it could not count on`() = runTest {
        assertEquals(
            "Here's an outfit for today. I have no forecast, so it doesn't take the weather into account. " +
                "It has no shoes.",
            said("What should I wear?", SuggestedOutfit(listOf(1, 2), misses = listOf(OutfitMiss.SHOES))),
        )
        assertEquals(
            "Here's an outfit for today, going by 10 to 16 °C with rain. I have no forecast, so the temperatures are a guess.",
            said("What should I wear in the rain?", SuggestedOutfit(listOf(1, 2), OutfitWeather(10.0, 16.0, isRaining = true, guessed = true))),
        )
        assertEquals(
            ChatResponse.Text("I can't put together an outfit for a date today from your clean clothes. It takes a top and a bottom, or a dress."),
            answer("Pick an outfit for a date", SuggestedOutfit(emptyList())),
        )
    }

    @Test
    fun `another question asks the engine nothing`() = runTest {
        assertNull(answer("What goes with my lucky socks of mine?", SuggestedOutfit(listOf(1, 2))))
        assertNull(answer("What goes with my black trousers that I wore on Friday?", SuggestedOutfit(listOf(1, 2))))
        assertNull(asked)
    }

    @Test
    fun `an outfit around a piece`() = runTest {
        val outfit = SuggestedOutfit(listOf(1, 7), OutfitWeather(2.0, 7.0))
        assertEquals("Here's an outfit with your black trousers for today, going by 2 to 7 °C.", said("What goes with my black trousers?", outfit))
        assertEquals(OutfitRequest(LocalDate(2026, 12, 27), pieces = setOf(7, 8)), asked)
        assertEquals(
            "Here's an outfit with your black trousers for work tomorrow, going by 2 to 7 °C.",
            said("what should I wear with my black trousers to work tomorrow?", outfit),
        )
        asked = null
        assertEquals(
            ChatResponse.Text("I'd build an outfit around your blue blazer, but nothing like that is clean right now."),
            answer("Make me an outfit with my blue blazer", outfit),
        )
        assertEquals(ChatResponse.Text("I can't find “green tie” in your closet."), answer("What goes with my green tie?", outfit))
        assertNull(asked)
    }

    @Test
    fun `the words around a piece are not taken for its name`() = runTest {
        val outfit = SuggestedOutfit(listOf(1, 10))
        answer("What goes with my coat for rain?", outfit)
        assertEquals(OutfitRequest(LocalDate(2026, 12, 27), pieces = setOf(10)), asked)
        answer("What should I wear around the house?", outfit)
        assertEquals(OutfitRequest(LocalDate(2026, 12, 27), "Loungewear"), asked)
        asked = null
        assertNull(answer("What goes with my running shorts?", outfit))
        assertNull(asked)
    }

    @Test
    fun `the answer says which day the outfit is for`() = runTest {
        val outfit = SuggestedOutfit(listOf(1, 2))
        assertEquals(LocalDate(2026, 12, 27), (answer("What should I wear?", outfit) as ChatResponse.WithOutfit).date)
        assertEquals(LocalDate(2026, 12, 28), (answer("What should I wear tomorrow?", outfit) as ChatResponse.WithOutfit).date)
    }
}
